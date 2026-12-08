import json,pathlib,sys,tempfile,unittest
from unittest.mock import patch
ROOT=pathlib.Path(__file__).resolve().parents[1]
sys.path.insert(0,str(ROOT/'app/src/main/python'))
from android_bridge import Bridge
from snapshot import stage_snapshot
from knowledge_memory import KnowledgeMemory,MAX_NOTES

class KnowledgeTests(unittest.TestCase):
    def setUp(self):
        self.tmp=tempfile.TemporaryDirectory();self.addCleanup(self.tmp.cleanup)
        self.bridge=Bridge(self.tmp.name)
        self.pid=self.bridge.team.execute('portfolio','Cinéma Niko')['id']
    def req(self,action,data):
        return json.loads(self.bridge.request('/api/knowledge/'+action,json.dumps(data)))
    def test_persistence_search_and_delete(self):
        data={'project_id':self.pid,'title':'Éclairage','body':'Lumière douce'}
        with patch('socket.socket',side_effect=AssertionError('network')):
            r=self.req('add',data);self.assertEqual(r['status'],200)
            duplicate=self.req('add',data)['value'];self.assertTrue(duplicate['duplicate']);self.assertEqual(duplicate['id'],r['value']['id'])
            self.bridge=Bridge(self.tmp.name)
            found=self.req('search',{'query':'ECLAIRAGE cinema','project_id':None})['value']
            self.assertEqual(found['matched'],1);self.assertEqual(found['notes'][0]['body'],'Lumière douce')
            self.assertEqual(self.req('search',{'query':'lumiere','project_id':'f'*32})['value']['matched'],0)
            self.assertEqual(self.req('delete',{'id':r['value']['id']})['status'],200)
            self.assertEqual(self.req('search',{'query':'','project_id':None})['value']['matched'],0)
    def test_limits(self):
        for data in ({'project_id':'../','title':'t','body':'b'},{'project_id':'f'*32,'title':'t','body':'b'},{'project_id':self.pid,'title':'','body':'b'},{'project_id':self.pid,'title':'t','body':'x'*4001}):
            self.assertEqual(self.req('add',data)['status'],400)
        for i in range(MAX_NOTES):self.bridge.knowledge.add(self.pid,'test',str(i))
        self.assertEqual(self.req('search',{'query':'','project_id':None})['value']['matched'],MAX_NOTES)
        self.assertEqual(len(self.req('search',{'query':'','project_id':None})['value']['notes']),20)
        with self.assertRaises(ValueError):self.bridge.knowledge.add(self.pid,'overflow','x')
        self.assertEqual(self.req('search',{'query':'x '*13,'project_id':None})['status'],400)
    def test_snapshot(self):
        self.bridge.knowledge.add(self.pid,'Source','Note conservée')
        archive=pathlib.Path(self.tmp.name)/'backup.zip'
        self.bridge.export_snapshot(archive)
        stage=stage_snapshot(archive,pathlib.Path(self.tmp.name)/'recovery')
        recovered=KnowledgeMemory(stage/'team.sqlite3')
        self.assertEqual(recovered.search('source')['notes'][0]['body'],'Note conservée')
        self.assertEqual(self.bridge.knowledge.search('source')['matched'],1)

if __name__=='__main__':unittest.main()
