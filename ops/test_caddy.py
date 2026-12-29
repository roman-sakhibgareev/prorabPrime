"""Run from repo root: python ops/test_caddy.py [local Caddy image]."""
import json
import subprocess
import sys
from pathlib import Path

IMAGE = sys.argv[1] if len(sys.argv) > 1 else 'caddy:2.11.6'
CHECK = r'''
set -eu
cat >/tmp/Caddyfile
caddy validate --config /tmp/Caddyfile
caddy start --config /tmp/Caddyfile
base=http://127.0.0.1:8081
wget -S -O /dev/null --header='Cookie: key=private' --header='Authorization: Bearer private' --header='X-Test: private' --header='X-Request-ID: private' "$base/api/test?token=private" 2>/tmp/headers
grep -qi 'X-Content-Type-Options: nosniff' /tmp/headers
grep -qi 'Referrer-Policy: no-referrer' /tmp/headers
grep -qi 'X-Request-ID: from-server' /tmp/headers
wget -qO /dev/null "$base/.well-known/acme-challenge/test"
for path in .env nested/.git/config %2eenv.local; do
    ! wget -S -O /dev/null "$base/$path" 2>/tmp/headers
    grep -q '404' /tmp/headers
done
caddy stop
cat /data/logs/access.json
'''

for file in ('Caddyfile.example', 'Caddyfile'):
    if not Path(file).exists() and file == 'Caddyfile':
        continue
    source = Path(file).read_text(encoding='utf-8')
    body = next(i for i, line in enumerate(source.splitlines())
                if not line.startswith(('#', ' ', '\t')) and line.endswith('{'))
    config = 'http://:8081 {\n' + '\n'.join(source.splitlines()[body + 1:])
    config = config.replace('server:8080', '127.0.0.1:8082') + '''
http://:8082 {
    header X-Request-ID from-server
    header Set-Cookie private
    respond 200
}
'''
    result = subprocess.run(['docker', 'run', '--rm', '-i', '--network', 'none',
                             IMAGE, 'sh', '-ec', CHECK], input=config, text=True,
                            capture_output=True, timeout=30)
    if result.returncode:
        raise RuntimeError(f'{file}: isolated validation or HTTP check failed')
    logs = [json.loads(line) for line in result.stdout.splitlines() if line.startswith('{')]
    assert len(logs) == 5 and 'private' not in json.dumps(logs)
    for row in logs:
        request = row['request']
        assert not {'headers', 'uri'} & request.keys() and 'resp_headers' not in row
        assert request['remote_ip'] == '127.0.0.1' and request['method'] == 'GET'
        assert row['duration'] >= 0 and row['path']
    assert logs[0]['path'] == '/api/test' and logs[0]['request_id'] == 'from-server'
    assert [row['status'] for row in logs] == [200, 200, 404, 404, 404]
    print(file, 'OK')