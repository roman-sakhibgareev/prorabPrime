import unittest
from datetime import datetime, timedelta, timezone
import backup


class Tests(unittest.TestCase):
    def test_retention(self):
        now = datetime.now(timezone.utc)
        rows = [(now - timedelta(hours=i*6), i) for i in range(2000)]
        keep = backup.retained(rows, 'regular', now)
        self.assertTrue(set(range(29)) <= keep)
        self.assertLessEqual(len(keep), 29+30+12+12)
        for fmt, n in [('%Y-%m-%d', 30), ('%G-%V', 12), ('%Y-%m', 12)]:
            buckets = list(dict.fromkeys(t.strftime(fmt) for t, _ in rows))[:n]
            self.assertTrue(set(buckets) <= {rows[i][0].strftime(fmt) for i in keep})
        self.assertEqual(backup.retained(rows[::-1], 'predeploy', now), set(range(10)))

    def test_local_scope(self):
        with backup.tempfile.TemporaryDirectory() as d:
            root = backup.Path(d)
            (root / 'initial').mkdir()
            now = datetime.now(timezone.utc)
            for i in range(11):
                (root / (now - timedelta(days=i)).strftime('%Y%m%dT%H%M%S%fZ')).mkdir()
            backup.trim_local(root, 'predeploy', now)
            self.assertEqual(len(list(root.iterdir())), 11)
            self.assertTrue((root / 'initial').is_dir())

    def test_archive(self):
        with backup.tempfile.TemporaryDirectory() as d:
            path = backup.Path(d) / 'uploads.tar.gz'
            with backup.tarfile.open(path, 'w:gz') as archive:
                archive.addfile(backup.tarfile.TarInfo('./photo'))
            backup.validate(path, ['photo'])
            with self.assertRaises(ValueError):
                backup.validate(path, ['photo', 'missing'])
            with self.assertRaises(ValueError):
                backup.validate(path, ['different'])

    def test_capture_rejects_purge_before_first_inventory(self):
        from unittest.mock import patch

        def run(args, *, check, stdin=None, stdout=None):
            if 'tar' in args:
                with backup.tarfile.open(fileobj=stdout, mode='w:gz') as archive:
                    archive.addfile(backup.tarfile.TarInfo('./obj/photo.jpg'))
            elif stdin is None:
                stdout.write(b'dump')

        copy = (b'COPY public.photos (object_id, file_name, thumb_file_name) FROM stdin;\n'
                b'obj\tphoto.jpg\tthumb.jpg\n\\.\n')
        with backup.tempfile.TemporaryDirectory() as d, patch.object(backup.sp, 'run', run), \
                patch.object(backup.sp, 'check_output', return_value=copy), \
                patch.object(backup, 'inventory', return_value=['obj/photo.jpg']):
            with self.assertRaisesRegex(ValueError, 'Missing upload'):
                backup.capture(backup.Path(d))
            self.assertFalse((backup.Path(d) / 'SHA256SUMS').exists())

    def test_scope(self):
        for tags in [['initial'], ['regular'], ['pp-managed-v1', 'regular', 'initial']]:
            self.assertFalse(backup.owned({'hostname':'prorabprime', 'tags':tags}, 'regular'))
        self.assertTrue(backup.owned({'hostname':'prorabprime', 'tags':['pp-managed-v1','regular']}, 'regular'))
