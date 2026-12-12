"""Private WebView bridge. No network, shell or arbitrary Python execution."""
import json
import tempfile
from threading import RLock
from pathlib import Path
from native_backend import NativeCockpit
from agent_team import AgentTeam, parse_plan, audit
from auto_repair import propose
from smart_debug import diagnose
from functional_test import functional_plan
from mcp_local import LocalMCPClient, VERSION
from mcp_pro import MCPProClient
from file_inbox import FileInbox
from document_engine import extract as extract_document
from subtitle_reader import extract as extract_subtitles, FORMATS as SUBTITLE_FORMATS
from data_archive_engine import extract as extract_data_archive, FORMATS as DATA_FORMATS
from file_factory import catalog as file_catalog, create as make_file
from format_registry import registry as format_registry
from studio_pro import catalog as studio_catalog, run as run_studio
from data_archive_engine import parse_json as strict_json
from smart_core import direct_route
from exact_arithmetic import calculate
from snapshot import create_snapshot, stage_snapshot
from recovery import prepare_recovery, select_workspace
from knowledge_memory import KnowledgeMemory

class Bridge:
    def __init__(self, private_dir):
        root=Path(private_dir)
        root.mkdir(parents=True,exist_ok=True)
        self.root=root
        self.lock=RLock()
        self.engine=NativeCockpit(root/'native-v3.sqlite3')
        self.team=AgentTeam(root/'team.sqlite3')
        self.knowledge=KnowledgeMemory(root/'team.sqlite3')
        self.mcp=LocalMCPClient()
        self.mcp_pro=MCPProClient()
        self.inbox=FileInbox(root/'inbox')
    def export_snapshot(self, dest):
        with self.lock:return create_snapshot(self.root,dest)
    def verify_snapshot(self, archive):
        """Check structure and hashes in a temporary private directory, without opening imported databases."""
        with self.lock, tempfile.TemporaryDirectory(prefix='niko-verify-',dir=self.root) as temp:
            stage=stage_snapshot(archive,temp)
            return json.dumps({'documents':len(FileInbox(stage/'inbox').list()),'activated':False})
    def prepare_recovery(self, base, archive):
        with self.lock:
            if self.root.resolve()!=Path(base).resolve():raise ValueError('Préparation réservée à l’espace original')
            return json.dumps(prepare_recovery(base,archive),ensure_ascii=False)
    def select_recovery(self, base, choice):
        with self.lock:
            if self.root.resolve() not in (Path(base).resolve(),Path(base).resolve()/'recovered-v1'):raise ValueError('Workspace invalide')
            return json.dumps(select_workspace(base,choice),ensure_ascii=False)
    def extract_document(self, ident, fmt):
        with self.lock:
            engine=extract_subtitles if isinstance(fmt,str) and fmt in SUBTITLE_FORMATS else extract_data_archive if isinstance(fmt,str) and fmt in DATA_FORMATS else extract_document
            return json.dumps(engine(self.inbox,ident,fmt),ensure_ascii=False)
    def create_file(self, fmt, text):
        return make_file(fmt,text)
    def request(self, path, body=''):
        # Do not block the WebView while the snapshot worker is streaming.
        if not self.lock.acquire(blocking=False):
            return json.dumps({'status':409,'value':{'error':'Sauvegarde ou opération locale en cours'}})
        try:return self._request(path,body)
        finally:self.lock.release()
    def _request(self, path, body):
        try:
            if not isinstance(path,str) or not isinstance(body,str) or len(body)>1200000:
                raise ValueError('Requête invalide')
            if path=='/api/smart/route' and body:
                data=json.loads(body)
                if not isinstance(data,dict) or set(data)!={'prompt'}:raise ValueError('Format invalide')
                result=direct_route(data['prompt'])
            elif path=='/api/smart/calculate' and body:
                data=strict_json(body)
                if not isinstance(data,dict) or set(data)!={'expression'}:raise ValueError('Format invalide')
                result=calculate(data['expression'])
            elif path=='/api/inbox/list' and not body:
                result=self.inbox.list()
            elif path in ('/api/inbox/read','/api/inbox/search') and body:
                data=json.loads(body)
                if not isinstance(data,dict):raise ValueError('Format invalide')
                if path.endswith('/read') and set(data)=={'id'}:result=self.inbox.read(data['id'])
                elif path.endswith('/search') and set(data)=={'query'}:result=self.inbox.search(data['query'])
                else:raise ValueError('Format invalide')
            elif path=='/api/studios/catalog' and not body:
                result=studio_catalog()
            elif path=='/api/studios/run' and body:
                if len(body)>65000:raise ValueError('Requête studio hors limites')
                data=strict_json(body)
                if not isinstance(data,dict) or set(data)!={'studio','parameters'}:raise ValueError('Paramètres studio invalides')
                result=run_studio(data['studio'],data['parameters'])
            elif path=='/api/files/registry' and not body:
                result=format_registry()
            elif path=='/api/files/formats' and not body:
                result=file_catalog()
            elif path=='/api/mcp-pro/catalog' and not body:
                result={'protocolVersion':VERSION,'transport':'in-process','tools':self.mcp_pro.list_tools(),'resources':self.mcp_pro.resources()}
            elif path=='/api/mcp-pro/call' and body:
                if len(body)>120000:raise ValueError('Requête MCP hors limites')
                data=strict_json(body)
                if not isinstance(data,dict) or set(data)!={'name','arguments'}:raise ValueError('Paramètres MCP invalides')
                result=self.mcp_pro.call(data['name'],data['arguments'])
            elif path=='/api/mcp-pro/read' and body:
                data=strict_json(body)
                if not isinstance(data,dict) or set(data)!={'uri'}:raise ValueError('Ressource invalide')
                result=self.mcp_pro.read(data['uri'])
            elif path=='/api/mcp-pro/audit' and not body:
                result={'calls':self.mcp_pro.server.calls,'recent':list(self.mcp_pro.server.audit),'persistent':False}
            elif path=='/api/mcp/tools' and not body:
                result={'protocolVersion':VERSION,'transport':'in-process','tools':self.mcp.list_tools()}
            elif path=='/api/mcp/call' and body:
                data=json.loads(body)
                if not isinstance(data,dict) or set(data)!={'name','input'}:raise ValueError('Format MCP invalide')
                result=self.mcp.call(data['name'],data['input'])
            elif path in ('/api/knowledge/add','/api/knowledge/search','/api/knowledge/delete') and body:
                data=json.loads(body)
                if not isinstance(data,dict):raise ValueError('Format invalide')
                if path.endswith('/add') and set(data)=={'project_id','title','body'}:result=self.knowledge.add(data['project_id'],data['title'],data['body'])
                elif path.endswith('/search') and set(data)=={'query','project_id'}:result=self.knowledge.search(data['query'],data['project_id'])
                elif path.endswith('/delete') and set(data)=={'id'}:result=self.knowledge.delete(data['id'])
                else:raise ValueError('Format mémoire invalide')
            elif path=='/api/team/functional-plan' and body:
                data=json.loads(body)
                if not isinstance(data,dict) or set(data)!={'id'}:raise ValueError('Format test invalide')
                result=functional_plan(self.team.get(data['id']))
            elif path=='/api/team/debug' and body:
                data=json.loads(body)
                if not isinstance(data,dict) or set(data)!={'html'}:raise ValueError('Format diagnostic invalide')
                result=diagnose(data['html'])
            elif path=='/api/team/repair' and body:
                data=json.loads(body)
                if not isinstance(data,dict) or set(data)!={'html'}:raise ValueError('Format diagnostic invalide')
                result=propose(data['html'],audit)
            elif path=='/api/team/history' and not body:
                result=self.team.history()
            elif path in ('/api/team/run','/api/team/get','/api/team/versions','/api/team/version','/api/team/save','/api/team/adopt') and body:
                data=json.loads(body)
                if not isinstance(data,dict):raise ValueError('Format invalide')
                if path=='/api/team/run' and set(data)=={'kind','prompt'}:
                    result=self.team.execute(parse_plan(data['kind']),data['prompt'])
                elif path=='/api/team/get' and set(data)=={'id'}:
                    result=self.team.get(data['id'])
                elif path=='/api/team/versions' and set(data)=={'id'}:result=self.team.versions(data['id'])
                elif path=='/api/team/version' and set(data)=={'id','revision'}:result={'html':self.team.version(data['id'],data['revision'])}
                elif path=='/api/team/save' and set(data)=={'id','base_revision','html'}:result=self.team.save_revision(data['id'],data['base_revision'],data['html'])
                elif path=='/api/team/adopt' and set(data)=={'prompt','html'}:result=self.team.adopt(data['prompt'],data['html'])
                else:raise ValueError('Format invalide')
            elif path=='/api/status' and not body:
                result=self.engine.status()
            elif path=='/api/workflow' and not body:
                result=self.engine.saved()
            elif path in ('/api/run','/api/workflow') and body:
                data=json.loads(body)
                if not isinstance(data,dict) or set(data)!={'steps'}:
                    raise ValueError('Format invalide')
                result=self.engine.execute(data['steps']) if path=='/api/run' else self.engine.save(data['steps'])
            else:
                return json.dumps({'status':404,'value':{'error':'Commande inconnue'}},ensure_ascii=False)
            status=200
        except (ValueError,TypeError,KeyError,RecursionError,UnicodeError) as e:
            status=400; result={'error':str(e)}
        except RuntimeError as e:
            status=409; result={'error':str(e)}
        return json.dumps({'status':status,'value':result},ensure_ascii=False)
