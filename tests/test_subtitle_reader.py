import hashlib
import json
import pathlib
import shutil
import subprocess
import tempfile
import unittest
import sys
sys.path.insert(0,str(pathlib.Path(__file__).resolve().parents[1]/'app/src/main/python'))
from format_extensions import create, EXAMPLE_CUES
from subtitle_reader import parse, extract


class SubtitleReaderTests(unittest.TestCase):
    def test_roundtrip(self):
        expected = json.loads(EXAMPLE_CUES)
        for source in ('srt', 'vtt'):
            for target in ('srt', 'vtt'):
                with self.subTest(source=source, target=target):
                    cues = parse(create(source, EXAMPLE_CUES), source)
                    self.assertEqual(cues, expected)
                    self.assertEqual(parse(create(target, json.dumps(cues)), target), expected)

    def test_bom_crlf_and_short_vtt(self):
        raw = b'\xef\xbb\xbfWEBVTT\r\n\r\n01:02.003 --> 01:04.005\r\nBonjour\r\n\r\n'
        self.assertEqual(parse(raw, 'vtt'), [{'start_ms':62003,'end_ms':64005,'text':'Bonjour'}])

    def test_reject_unsupported(self):
        for raw, fmt in [(b'1\n00:00:00,000 --> 00:00:00,000\nX','srt'),(b'2\n00:00:00,000 --> 00:00:01,000\nX','srt'),(b'WEBVTT\n\n00:00.000 --> 00:01.000 align:start\nX','vtt'),(b'WEBVTT\n\nNOTE text\nX','vtt'),(b'WEBVTT\n\n00:00.000 --> 00:01.000\n<b>X</b>','vtt'),(b'\xff','srt'),(b'X'*64001,'srt'),(b'WEBVTT\n\n00:00.000 --> 00:02.000\nX\n\n00:01.000 --> 00:03.000\nY','vtt')]:
            with self.subTest(raw=raw[:60],fmt=fmt), self.assertRaises(ValueError):
                parse(raw,fmt)

    def test_integrity_and_report(self):
        with tempfile.TemporaryDirectory() as d:
            path=pathlib.Path(d)/'payload';raw=create('srt',EXAMPLE_CUES);path.write_bytes(raw)
            class Inbox:
                def entry(self, ident):
                    return {'bytes':len(raw),'sha256':hashlib.sha256(raw).hexdigest()}, path
            report=extract(Inbox(),'id','srt')
            self.assertTrue(report['originalPreserved']);self.assertEqual(report['cueCount'],2)
            self.assertEqual(json.loads(report['text']),json.loads(EXAMPLE_CUES))
            path.write_bytes(raw.replace(b'Niko',b'XXXX'))
            with self.assertRaises(ValueError):extract(Inbox(),'id','srt')

    @unittest.skipUnless(shutil.which('ffprobe'), 'ffprobe unavailable')
    def test_shift_and_independent_timing(self):
        cues=parse(create('srt',EXAMPLE_CUES),'srt')
        for cue in cues:
            cue['start_ms']+=500;cue['end_ms']+=500
        with tempfile.TemporaryDirectory() as d:
            p=pathlib.Path(d)/'shifted.vtt';p.write_bytes(create('vtt',json.dumps(cues)))
            out=json.loads(subprocess.check_output(['ffprobe','-v','error','-show_packets','-of','json',str(p)],timeout=15))
            self.assertEqual([float(x['pts_time']) for x in out['packets']],[0.5,2.5])
            self.assertEqual([float(x['duration_time']) for x in out['packets']],[1.5,1.5])
