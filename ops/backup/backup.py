import hashlib
import json
import msvcrt
import os
import re
import shutil
import subprocess as sp
import sys
import tarfile
import tempfile
from datetime import datetime, timedelta, timezone
from pathlib import Path


BASE = Path(os.environ['LOCALAPPDATA']) / 'ProrabPrime/Backup'
STATUS = Path(__file__).resolve().parents[2] / 'data/backups/status.json'
TAG = 'pp-managed-v1'
HOST = 'prorabprime'


def retained(rows, group, now):
    ordered = sorted(rows, reverse=True)
    if group == 'predeploy':
        return {key for _, key in ordered[:10]}
    keep = {key for stamp, key in ordered if stamp >= now - timedelta(days=7)}
    for fmt, limit in [('%Y-%m-%d', 30), ('%G-%V', 12), ('%Y-%m', 12)]:
        seen = set()
        for stamp, key in ordered:
            bucket = stamp.strftime(fmt)
            if bucket not in seen:
                keep.add(key)
                seen.add(bucket)
            if len(seen) == limit:
                break
    return keep


def owned(row, group):
    return row.get('hostname') == HOST and set(row.get('tags') or []) == {TAG, group}


def validate(path, expected):
    with tarfile.open(path, 'r:gz') as archive:
        names = [m.name.removeprefix('./') for m in archive if m.isfile() or m.islnk()]
    if sorted(names) != sorted(expected):
        raise ValueError('Upload manifest mismatch')
    import gzip
    with gzip.open(path) as stream:
        while stream.read(1024 * 1024):
            pass


def inventory():
    raw = sp.check_output(['docker.exe', 'exec', 'prorabprime-server-1', 'sh', '-ec',
                           'cd /data/uploads && find . -type f -print0'])
    return sorted(name.removeprefix('./') for name in raw.decode().split('\0') if name)


def required_uploads(db):
    # Read the dump itself: a purge can precede both filesystem inventories.
    with db.open('rb') as src:
        sql = sp.check_output(['docker.exe', 'exec', '-i', 'prorabprime-postgres-1', 'pg_restore',
                               '-a', '-n', 'public', '-t', 'photos', '-f', '-'], stdin=src)
    lines = iter(sql.decode().split('\n'))
    for line in lines:
        header = re.fullmatch(r'COPY public\.photos \((.+)\) FROM stdin;', line)
        if header:
            columns = header[1].split(', ')
            indexes = [columns.index(key) for key in ('object_id', 'file_name', 'thumb_file_name')]
            break
    else:
        raise ValueError('Missing photos COPY')
    required = set()
    for line in lines:
        if line == r'\.':
            return required
        fields = line.split('\t')
        if len(fields) != len(columns):
            raise ValueError('Invalid photos COPY row')
        obj, photo, thumb = (fields[i] for i in indexes)
        required.update((f'{obj}/{photo}', f'{obj}/{thumb}'))
    raise ValueError('Incomplete photos COPY')


def capture(folder):
    db = folder / 'db.dump'
    uploads = folder / 'uploads.tar.gz'
    with db.open('wb') as out:
        sp.run(['docker.exe', 'exec', 'prorabprime-postgres-1', 'sh', '-ec',
                'exec pg_dump -Fc -U "$POSTGRES_USER" -d prorab'], stdout=out, check=True)
    with db.open('rb') as src:
        sp.run(['docker.exe', 'exec', '-i', 'prorabprime-postgres-1', 'pg_restore', '-f', '/dev/null'],
               stdin=src, check=True)
    names = inventory()
    with uploads.open('wb') as out:
        sp.run(['docker.exe', 'exec', 'prorabprime-server-1', 'tar', '-czf', '-', '-C', '/data/uploads', '.'],
               stdout=out, check=True)
    validate(uploads, names)
    if not required_uploads(db).issubset(names):
        raise ValueError('Missing upload referenced by database dump')
    if inventory() != names:
        raise ValueError('Uploads changed')
    with (folder / 'SHA256SUMS').open('wb') as out:
        for path in (db, uploads):
            digest = hashlib.sha256()
            with path.open('rb') as src:
                for block in iter(lambda: src.read(1048576), b''):
                    digest.update(block)
            out.write(f'{digest.hexdigest()}  {path.name}\n'.encode())
    return len(names)


def publish(status, **changes):
    status.update(changes)
    tmp = STATUS.with_suffix('.tmp')
    tmp.write_text(json.dumps(status), encoding='utf8')
    tmp.replace(STATUS)


def trim_local(root, group, now):
    fmt = '%Y%m%dT%H%M%S%fZ'
    folder = root / now.strftime(fmt)
    local = [(datetime.strptime(d.name, fmt).replace(tzinfo=timezone.utc), d)
             for d in root.iterdir() if re.fullmatch(r'\d{8}T\d{12}Z', d.name) and d.is_dir()]
    for old in {d for _, d in local} - retained(local, group, now) - {folder}:
        shutil.rmtree(old)


def run(group):
    now = datetime.now(timezone.utc)
    root = BASE / TAG / group
    root.mkdir(exist_ok=True, parents=True)
    status = dict(state='running', last_attempt=now.isoformat(), last_success=None,
                  snapshot='', message='Local capture', local_path='')
    if STATUS.exists():
        previous = json.loads(STATUS.read_text(encoding='utf8'))
        for key in ('last_success', 'snapshot', 'local_path'):
            status[key] = previous.get(key, status[key])
    publish(status)
    try:
        fmt = '%Y%m%dT%H%M%S%fZ'
        folder = root / now.strftime(fmt)
        with tempfile.TemporaryDirectory(dir=root) as staging:
            count = capture(Path(staging))
            Path(staging).rename(folder)
        publish(status, local_path=str(folder), message='Cloud backup', snapshot='')
        trim_local(root, group, now)
        bin_dir = Path(os.environ['LOCALAPPDATA']) / 'Microsoft/WinGet/Links'
        env = dict(os.environ, RCLONE_CONFIG=str(BASE / 'google-drive.conf'),
                   RESTIC_REPOSITORY='rclone:ppdrive:ProrabPrime/Backups')
        env['PATH'] = str(bin_dir) + ';' + os.environ['PATH']
        env['RESTIC_PASSWORD'] = sp.check_output(['powershell.exe', '-NoProfile', '-NonInteractive', '-Command',
            "$ErrorActionPreference='Stop'; $s=Get-Content recovery.dpapi | ConvertTo-SecureString; "
            "[Net.NetworkCredential]::new('backup',$s).Password"], cwd=BASE).decode('ascii').strip()

        def restic(*args):
            return sp.check_output([bin_dir / 'restic.exe', '--json', *args], env=env, cwd=folder)

        output = restic('backup', '--host', HOST, '--tag', TAG, '--tag', group,
                        'db.dump', 'uploads.tar.gz', 'SHA256SUMS')
        snapshot = json.loads(output.splitlines()[-1])['snapshot_id']
        publish(status, snapshot=snapshot, message='Verify cloud and apply retention')
        rows = [(datetime.fromisoformat(re.sub(r'\.\d+', '', r['time']).replace('Z', '+00:00')).astimezone(timezone.utc), r['id'])
                for r in json.loads(restic('snapshots', '--host', HOST, '--tag', TAG)) if owned(r, group)]
        if snapshot not in dict((key, t) for t, key in rows):
            raise ValueError('Missing snapshot')
        expired = {key for _, key in rows} - retained(rows, group, now) - {snapshot}
        if expired:
            restic('forget', '--prune', *sorted(expired))
        publish(status, state='success', last_success=datetime.now(timezone.utc).isoformat(),
                message=f'{group}: dump verified, {count} uploads verified')
    except Exception as error:
        publish(status, state='error', message=f"{status['message']}: {type(error).__name__}")
        raise


if __name__ == '__main__':
    STATUS.parent.mkdir(parents=True, exist_ok=True)
    with (BASE / 'backup.lock').open('a+b') as lock:
        lock.seek(0)
        msvcrt.locking(lock.fileno(), msvcrt.LK_NBLCK, 1)
        run('predeploy' if sys.argv[1] == 'deploy' else 'regular')