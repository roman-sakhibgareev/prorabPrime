"""Local control panel for the ProrabPrime host: http://127.0.0.1:8099 (loopback only)."""
import datetime
import http.client
import http.server
import json
import os
import shutil
import socket
import ssl
import subprocess
import sys
import threading
import time
import urllib.request
import webbrowser
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
PANEL_DATA = ROOT / "data" / "panel"
BACKUPS = ROOT / "data" / "backups"
CADDY_LOG = PANEL_DATA / "caddy.log"
PORT = 8099
DOCKER_BIN = r"C:\Program Files\Docker\Docker\resources\bin"
DOCKER_DESKTOP = r"C:\Program Files\Docker\Docker\Docker Desktop.exe"
# Full path: CreateProcess resolves the executable from this process's PATH, not the child env.
DOCKER = shutil.which("docker") or os.path.join(DOCKER_BIN, "docker.exe")
COMPOSE = [DOCKER, "compose", "--profile", "server"]
NO_WINDOW = 0x08000000
DETACHED = 0x00000008 | 0x00000200 | 0x01000000  # detached, new group, breakaway from job

ENV = os.environ.copy()
ENV["PATH"] = DOCKER_BIN + os.pathsep + ENV.get("PATH", "")


def read_env():
    values = {}
    path = ROOT / ".env"
    if path.exists():
        for line in path.read_text(encoding="utf-8-sig").splitlines():
            if "=" in line and not line.lstrip().startswith("#"):
                key, value = line.split("=", 1)
                values[key.strip()] = value.strip()
    return values


def domain():
    for line in (ROOT / "Caddyfile").read_text(encoding="utf-8").splitlines():
        line = line.strip()
        if line.endswith("{") and "." in line and not line.startswith(("#", "handle", "file_server")):
            return line[:-1].strip().replace("https://", "")
    return None


def run(cmd, timeout=20):
    try:
        result = subprocess.run(cmd, cwd=ROOT, env=ENV, capture_output=True, timeout=timeout,
                                creationflags=NO_WINDOW)
        out = (result.stdout + result.stderr).decode("utf-8", "replace")
        return result.returncode, out
    except (OSError, subprocess.TimeoutExpired) as error:
        return -1, str(error)


def port_open(port, host="127.0.0.1"):
    try:
        with socket.create_connection((host, port), timeout=1.5):
            return True
    except OSError:
        return False


def http_health():
    try:
        with urllib.request.urlopen("http://127.0.0.1:8080/health", timeout=3) as response:
            return json.loads(response.read(512)).get("status") == "ok"
    except Exception:  # noqa: BLE001 - any failure means "not healthy"
        return False


def https_health(name):
    if not name:
        return False
    connection = http.client.HTTPConnection("127.0.0.1", 443, timeout=4)
    try:
        connection.connect()
        connection.sock = ssl.create_default_context().wrap_socket(connection.sock, server_hostname=name)
        connection.request("GET", "/health", headers={"Host": name})
        return connection.getresponse().status == 200
    except Exception:  # noqa: BLE001
        return False
    finally:
        connection.close()


def status():
    code, _ = run([DOCKER, "info", "--format", "{{.ServerVersion}}"], timeout=8)
    engine = code == 0
    containers = {}
    if engine:
        code, out = run(COMPOSE + ["ps", "-a", "--format", "json"])
        for line in out.splitlines():
            line = line.strip()
            if line.startswith("{"):
                item = json.loads(line)
                containers[item["Service"]] = {"state": item.get("State"), "status": item.get("Status")}
    name = domain()
    return {
        "docker": engine,
        "postgres": containers.get("postgres"),
        "server": containers.get("server"),
        "health": http_health(),
        "caddy": port_open(443) and port_open(2019),
        "https": https_health(name),
        "domain": name,
        "time": datetime.datetime.now().strftime("%H:%M:%S"),
    }


class Job:
    def __init__(self):
        self.lock = threading.Lock()
        self.name, self.running, self.log, self.ok = None, False, "", None

    def start(self, name, steps):
        with self.lock:
            if self.running:
                return False
            self.name, self.running, self.log, self.ok = name, True, "", None
        threading.Thread(target=self._run, args=(steps,), daemon=True).start()
        return True

    def write(self, text):
        with self.lock:
            self.log = (self.log + text)[-60000:]

    def _run(self, steps):
        ok = True
        try:
            for step in steps:
                if callable(step):
                    ok = step(self) is not False
                else:
                    ok = self._stream(step)
                if not ok:
                    break
        except Exception as error:  # noqa: BLE001
            self.write("\nERROR: %s\n" % error)
            ok = False
        with self.lock:
            self.running, self.ok = False, ok
        self.write("\n=== %s ===\n" % ("DONE" if ok else "FAILED"))

    def _stream(self, cmd):
        self.write("\n> %s\n" % " ".join(cmd))
        process = subprocess.Popen(cmd, cwd=ROOT, env=ENV, stdout=subprocess.PIPE, stderr=subprocess.STDOUT,
                                   creationflags=NO_WINDOW)
        for line in process.stdout:
            self.write(line.decode("utf-8", "replace"))
        return process.wait() == 0

    def snapshot(self):
        with self.lock:
            return {"name": self.name, "running": self.running, "log": self.log, "ok": self.ok}


JOB = Job()


def start_docker_desktop(job):
    if run([DOCKER, "info"], timeout=8)[0] == 0:
        job.write("Docker engine already running.\n")
        return True
    job.write("Starting Docker Desktop...\n")
    subprocess.Popen([DOCKER_DESKTOP], creationflags=DETACHED, close_fds=True)
    for _ in range(60):
        time.sleep(3)
        if run([DOCKER, "info"], timeout=8)[0] == 0:
            job.write("Docker engine is ready.\n")
            return True
    job.write("Docker engine did not start within 3 minutes.\n")
    return False


def start_caddy(job):
    if port_open(2019):
        job.write("Caddy already running.\n")
        return True
    caddy = shutil.which("caddy")
    if not caddy:
        job.write("caddy.exe not found on PATH.\n")
        return False
    PANEL_DATA.mkdir(parents=True, exist_ok=True)
    log = open(CADDY_LOG, "ab")
    subprocess.Popen([caddy, "run", "--config", str(ROOT / "Caddyfile"), "--adapter", "caddyfile"], cwd=ROOT,
                     stdout=log, stderr=subprocess.STDOUT, stdin=subprocess.DEVNULL,
                     creationflags=DETACHED | NO_WINDOW, close_fds=True)
    for _ in range(20):
        time.sleep(0.5)
        if port_open(2019):
            job.write("Caddy started (log: data/panel/caddy.log).\n")
            return True
    job.write("Caddy did not start; see data/panel/caddy.log.\n")
    return False


def stop_caddy(job):
    if not port_open(2019):
        job.write("Caddy is not running.\n")
        return True
    code, out = run([shutil.which("caddy") or "caddy", "stop"])
    job.write(out or "Caddy stopped.\n")
    return code == 0


def backup(job):
    BACKUPS.mkdir(parents=True, exist_ok=True)
    user = read_env().get("DB_USER", "prorab")
    target = BACKUPS / ("prorab-%s.dump" % datetime.datetime.now().strftime("%Y%m%d-%H%M%S"))
    job.write("Dumping database to %s\n" % target)
    with open(target, "wb") as output:
        result = subprocess.run([DOCKER, "compose", "exec", "-T", "postgres", "pg_dump", "-U", user, "-d", "prorab",
                                 "-Fc"], cwd=ROOT, env=ENV, stdout=output, stderr=subprocess.PIPE,
                                creationflags=NO_WINDOW, timeout=300)
    if result.returncode != 0 or target.stat().st_size == 0:
        job.write(result.stderr.decode("utf-8", "replace"))
        return False
    job.write("Backup done: %d KB\n" % (target.stat().st_size // 1024))
    return True


ACTIONS = {
    "start_all": [start_docker_desktop, COMPOSE + ["up", "-d"], start_caddy],
    "stop_all": [stop_caddy, COMPOSE + ["stop"]],
    "start_server": [start_docker_desktop, COMPOSE + ["up", "-d"]],
    "stop_server": [COMPOSE + ["stop"]],
    "restart_server": [COMPOSE + ["restart", "server"]],
    "start_caddy": [start_caddy],
    "stop_caddy": [stop_caddy],
    "start_docker": [start_docker_desktop],
    "deploy": [backup, [str(ROOT / "gradlew.bat"), ":server:buildFatJar", ":web:wasmJsBrowserDistribution"],
               COMPOSE + ["up", "-d", "--build"]],
    "backup": [backup],
}


def logs(which):
    if which == "caddy":
        if not CADDY_LOG.exists():
            return "No Caddy log yet (only Caddy started from this panel writes data/panel/caddy.log)."
        with open(CADDY_LOG, "rb") as handle:
            handle.seek(0, 2)
            handle.seek(max(0, handle.tell() - 40000))
            return handle.read().decode("utf-8", "replace")
    service = "postgres" if which == "postgres" else "server"
    return run(COMPOSE + ["logs", "--no-color", "--tail", "200", service])[1]


class Handler(http.server.BaseHTTPRequestHandler):
    def log_message(self, *args):
        pass

    def send(self, code, body, kind="application/json"):
        data = body.encode("utf-8") if isinstance(body, str) else body
        self.send_response(code)
        self.send_header("Content-Type", kind)
        self.send_header("Cache-Control", "no-store")
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)

    def do_GET(self):
        if self.path == "/":
            self.send(200, (Path(__file__).parent / "index.html").read_bytes(), "text/html; charset=utf-8")
        elif self.path == "/api/status":
            self.send(200, json.dumps(status()))
        elif self.path == "/api/job":
            self.send(200, json.dumps(JOB.snapshot()))
        elif self.path.startswith("/api/logs/"):
            self.send(200, json.dumps({"log": logs(self.path.rsplit("/", 1)[1])}))
        else:
            self.send(404, "{}")

    def do_POST(self):
        # A custom header cannot be sent cross-origin without a preflight, which this server never approves.
        if self.headers.get("X-Panel") != "1" or not self.path.startswith("/api/action/"):
            self.send(403, "{}")
            return
        action = self.path.rsplit("/", 1)[1]
        if action not in ACTIONS:
            self.send(404, "{}")
            return
        started = JOB.start(action, ACTIONS[action])
        self.send(200 if started else 409, json.dumps({"started": started}))


def main():
    # --startup: launched at Windows logon; brings everything up without opening a browser.
    startup = "--startup" in sys.argv
    try:
        server = http.server.ThreadingHTTPServer(("127.0.0.1", PORT), Handler)
    except OSError:
        if not startup:
            webbrowser.open("http://127.0.0.1:%d" % PORT)  # already running
        return
    if startup:
        JOB.start("start_all", ACTIONS["start_all"])
    else:
        webbrowser.open("http://127.0.0.1:%d" % PORT)
    server.serve_forever()


if __name__ == "__main__":
    main()
