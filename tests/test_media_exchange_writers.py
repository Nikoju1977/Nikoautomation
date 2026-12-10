import json
from pathlib import Path
import struct
import subprocess
import sys
import tempfile
import unittest

sys.path.insert(0,str(Path(__file__).resolve().parents[1]/'app/src/main/python'))
from media_exchange_writers import FORMATS,create


class MediaExchangeTests(unittest.TestCase):
    def decode(self,fmt,text,args):
        with tempfile.TemporaryDirectory() as d:
            path=Path(d)/('sample.'+fmt)
            path.write_bytes(create(fmt,text))
            return subprocess.run(['ffmpeg','-v','error','-i',str(path)]+args+['pipe:1'],capture_output=True,check=True,timeout=20).stdout

    def test_audio_exact_pcm(self):
        samples=[0,1000,-1000,32767,-32768]
        for fmt in ('au','caf'):
            for rate in (8000,16000,22050,44100,48000):
                with self.subTest(fmt=fmt,rate=rate):
                    text=json.dumps({'rate':rate,'samples':samples})
                    self.assertEqual(self.decode(fmt,text,['-f','s16be','-acodec','pcm_s16be']),struct.pack('>5h',*samples))

    def test_images_exact_pixels(self):
        for fmt in ('pam','xpm'):
            for w,h in ((1,1),(3,2),(128,2)):
                with self.subTest(fmt=fmt,w=w,h=h):
                    samples=[i%256 for i in range(w*h*3)]
                    self.assertEqual(self.decode(fmt,json.dumps({'width':w,'height':h,'samples':samples}),['-f','rawvideo','-pix_fmt','rgb24','-frames:v','1']),bytes(samples))

    def test_subtitle_demux(self):
        text='[{"start_ms":1200,"end_ms":2500,"text":"Bonjour Niko"},{"start_ms":3000,"end_ms":4000,"text":"Studio Niko"}]'
        for fmt in ('ass','lrc'):
            with self.subTest(fmt=fmt):
                raw=self.decode(fmt,text,['-f','srt']).decode()
                self.assertIn('00:00:01,200 -->',raw)
                self.assertIn('00:00:03,000 -->',raw)
                self.assertIn('Bonjour Niko',raw)
                if fmt=='ass':self.assertIn('00:00:02,500',raw)

    def test_calendar_and_contact_folding(self):
        data=json.loads(FORMATS['ics'][2]);data['summary']='é'*100+',;\\'
        raw=create('ics',json.dumps(data))
        self.assertTrue(all(len(line)<=75 for line in raw.split(b'\r\n')))
        text=raw.replace(b'\r\n ',b'').decode()
        self.assertIn('SUMMARY:'+'é'*100+r'\,\;\\',text)
        self.assertIn('DTSTART:20261211T120000Z\r\nDTEND:20261211T130000Z',text)
        self.assertTrue(text.endswith('END:VEVENT\r\nEND:VCALENDAR\r\n'))
        raw=create('vcf',json.dumps({'given':'Niko','family':'é'*98+',;','email':'niko@example.org'}))
        self.assertTrue(all(len(line)<=75 for line in raw.split(b'\r\n')))
        text=raw.replace(b'\r\n ',b'').decode()
        self.assertIn('N:'+'é'*98+r'\,\;;Niko;;;',text)
        self.assertIn('EMAIL;TYPE=INTERNET:niko@example.org',text)

    def test_examples(self):
        for fmt,(_,_,text) in FORMATS.items():
            with self.subTest(fmt=fmt):self.assertGreater(len(create(fmt,text)),0)

    def test_reject_invalid(self):
        for fmt in FORMATS:
            for text in ('{}','{"a":1,"a":2}','{"x":NaN}'):
                with self.subTest(fmt=fmt,text=text),self.assertRaises(ValueError):create(fmt,text)
        for fmt,text in [('ass','[{"start_ms":1,"end_ms":100,"text":"x"}]'),('lrc','[{"start_ms":0,"end_ms":100,"text":"[bad]"}]'),('au','{"rate":8000,"samples":[32768]}'),('caf','{"rate":1,"samples":[0]}'),('pam','{"width":1,"height":1,"samples":[0,0]}'),('xpm','{"width":1,"height":1,"samples":[0,0,true]}'),('ics','{"uid":"a","summary":"b","stamp":"20261210T120000Z","start":"20261211T130000Z","end":"20261211T120000Z"}'),('vcf','{"given":"a","family":"b","email":"x\\ny@example.org"}')]:
            with self.subTest(fmt=fmt,text=text),self.assertRaises(ValueError):create(fmt,text)
        colors=[v for i in range(272) for v in (i//256,i%256,0)]
        with self.assertRaises(ValueError):create('xpm',json.dumps({'width':17,'height':16,'samples':colors}))


if __name__=='__main__':unittest.main()
