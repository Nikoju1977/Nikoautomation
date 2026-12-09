import json,sys,tempfile,unittest,hashlib,math
from pathlib import Path
sys.path.insert(0,str(Path(__file__).resolve().parents[1]/'app/src/main/python'))
from studio_pro import catalog,run
from agent_team import KINDS
from android_bridge import Bridge
from file_factory import create

class ProfessionalStudioTests(unittest.TestCase):
    def test_examples_all_twelve(self):
        items=catalog()
        self.assertEqual(len(items),12)
        self.assertEqual({x['id'] for x in items},set(KINDS))
        for item in items:
            with self.subTest(studio=item['id']):
                p=item['example'];r=run(item['id'],p)
                self.assertEqual(r,run(item['id'],p))
                expected=hashlib.sha256(json.dumps(p,sort_keys=True,ensure_ascii=True,allow_nan=False,separators=(',',':')).encode()).hexdigest()
                self.assertEqual(r['inputSha256'],expected)
                self.assertEqual(json.loads(create('json',json.dumps(r))),r)
    def test_numeric_results(self):
        def calc(k,**p):return run(k,p)['result']
        self.assertEqual(calc('calculator',a='0.1',b='0.2',operation='+')['result'],'0.3')
        self.assertEqual(calc('calculator',a='2',b='3',operation='*')['result'],'6')
        self.assertEqual(calc('budget',income='700',fixed='50',variable='100',reserve='50',days=20)['dailyEUR'],'25.00')
        self.assertTrue(calc('budget',income='10',fixed='15',variable='0',reserve='0',days=2)['deficit'])
        self.assertAlmostEqual(calc('units',value=100,**{'from':'km/h','to':'m/s'})['value'],100/3.6)
        self.assertAlmostEqual(calc('units',value=32,**{'from':'F','to':'C'})['value'],0)
        self.assertAlmostEqual(calc('units',value=1,**{'from':'lb','to':'kg'})['value'],.45359237)
        self.assertEqual(calc('contrast',foreground='#000000',background='#ffffff')['ratio'],21)
        self.assertFalse(calc('contrast',foreground='#777777',background='#777777')['aaNormal'])
        rhythm=calc('rhythm',bpm=120,beatsPerBar=4,bars=64,sampleRate=48000)
        self.assertEqual(rhythm['durationSeconds'],128);self.assertEqual(rhythm['quarterSamples'],24000);self.assertEqual(rhythm['dottedEighthMs'],375)
        exp=calc('exposure',aperture=4,shutterSeconds=.015625,iso=100,targetIso=200,ndStops=3)
        self.assertEqual(exp['ev100'],10);self.assertEqual(exp['equivalentShutterSeconds'],.0625)
        v=calc('video',videoMbps=100,audioKbps=0,minutes=60,fps=25,capacityGB=40,overheadPercent=0)
        self.assertEqual(v['storageGB'],45);self.assertEqual(v['estimatedFrames'],90000);self.assertFalse(v['fitsCapacity'])
        s=calc('statistics',values=[2,4,6,8])
        self.assertEqual(s['mean'],5);self.assertAlmostEqual(s['populationStdDev'],math.sqrt(5));self.assertAlmostEqual(s['sampleStdDev'],math.sqrt(20/3))
        self.assertIsNone(calc('statistics',values=[1])['sampleStdDev'])
        g=calc('geometry',shape='rectangle',width=4,height=3,depth=2)
        self.assertEqual(g['areaM2'],12);self.assertEqual(g['perimeterM'],14);self.assertEqual(g['extrusionVolumeM3'],24);self.assertEqual(g['extrusionSurfaceM2'],52)
        e=calc('geometry',shape='ellipse',width=2,height=2,depth=1);self.assertAlmostEqual(e['areaM2'],math.pi);self.assertAlmostEqual(e['perimeterM'],2*math.pi)
    def test_text_portfolio_tasks(self):
        t=run('text',{'source':'Été été l’été.','wordsPerMinute':200})['result']
        self.assertEqual(t['words'],3);self.assertEqual(t['topWords'][0],{'word':'été','count':2})
        p=run('portfolio',{'name':'Niko','bio':'Cinéma','projects':[{'title':'Ancien','description':'Texte','role':'Image','year':2020},{'title':'Récent','description':'Texte','role':'Réalisation','year':2026}],'contact':''})['result']
        self.assertEqual(p['projects'][0]['title'],'Récent');self.assertIn('2026 — Récent',p['draft'])
        def task(title,minutes,priority,blocked=False,done=False):return dict(title=title,minutes=minutes,priority=priority,blocked=blocked,done=done)
        t=run('tasks',{'capacityMinutes':90,'tasks':[task('B',40,3),task('A',60,5),task('C',30,1),task('D',5,5,True),task('E',1,5,False,True)]})['result']
        self.assertEqual([x['title'] for x in t['scheduled']],['A','C']);self.assertEqual(t['remainingMinutes'],0);self.assertEqual(len(t['blocked']),1);self.assertEqual(t['doneCount'],1)
    def test_guardrails_and_bridge(self):
        for item in catalog():
            with self.subTest(studio=item['id']):
                with self.assertRaises(ValueError):run(item['id'],{**item['example'],'extra':1})
                with self.assertRaises(ValueError):run(item['id'],{})
        for k,p in [('calculator',dict(a='1',b='0',operation='/')),('units',{'value':1,'from':'kg','to':'m'}),('statistics',{'values':[True]}),('statistics',{'values':[float('nan')]}),('contrast',{'foreground':'#xyz','background':'#ffffff'})]:
            with self.subTest(studio=k),self.assertRaises(ValueError):run(k,p)
        with tempfile.TemporaryDirectory() as d:
            b=Bridge(d)
            self.assertEqual(len(json.loads(b.request('/api/studios/catalog'))['value']),12)
            for item in catalog():
                envelope=json.loads(b.request('/api/studios/run',json.dumps({'studio':item['id'],'parameters':item['example']})))
                self.assertEqual(envelope['status'],200);self.assertEqual(envelope['value'],run(item['id'],item['example']))
            for body in ('{"studio":"calculator","studio":"budget","parameters":{}}','{"studio":"calculator","parameters":{"a":"1","b":"0","operation":"/"}}','{"studio":"statistics","parameters":{"values":[NaN]}}'):
                self.assertEqual(json.loads(b.request('/api/studios/run',body))['status'],400)
            self.assertEqual(b.team.history(),[])
if __name__=='__main__':unittest.main()
