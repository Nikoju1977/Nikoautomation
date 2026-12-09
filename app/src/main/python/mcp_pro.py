"""MCP 2025-11-25 subset: read-only local tools, static resources, bounded stdio.
Separate from the RC35 legacy client to preserve its public contract.
"""
import json
import sys
import hashlib
import secrets
from collections import deque
from threading import RLock
from native_worker import catalog, transform, LIMIT
from studio_pro import catalog as studios, run as studio_run
from format_registry import registry
from data_archive_engine import parse_json

VERSION='2025-11-25'
MAX_REQUEST=120000
MAX_REPLY=240000
PAGE=32
CAPABILITIES={'tools':{'listChanged':False},'resources':{'listChanged':False,'subscribe':False}}
RESOURCES={
    'niko://catalog/formats':('Registre des formats',registry),
    'niko://catalog/studios':('Catalogue des ateliers',studios)
}

def compact(value):
    return json.dumps(value,ensure_ascii=True,allow_nan=False,separators=(',',':'),sort_keys=True)
def schema(example):
    # Shape inferred from trusted catalog examples, semantic bounds enforced by studio_run.
    if isinstance(example,dict):
        return {'type':'object','properties':{k:schema(v) for k,v in example.items()},'required':list(example),'additionalProperties':False}
    if isinstance(example,list):
        return {'type':'array','items':schema(example[0]) if example else {},'minItems':1,'maxItems':1000}
    if type(example) is bool:return {'type':'boolean'}
    if type(example) is int:return {'type':'integer'}
    if type(example) is float:return {'type':'number'}
    return {'type':'string'}

def definitions():
    out={}
    annotations={'readOnlyHint':True,'destructiveHint':False,'idempotentHint':True,'openWorldHint':False}
    for item in catalog():
        name=item['id']
        out[name]={'name':name,'title':item['label'],'description':item['description'],
                   'inputSchema':{'type':'object','properties':{'input':{'type':'string','maxLength':LIMIT}},'required':['input'],'additionalProperties':False},
                   'annotations':dict(annotations)}
    for item in studios():
        name='studio.'+item['id']
        if name in out:raise RuntimeError('Tool collision')
        out[name]={'name':name,'title':item['label'],'description':item['description'],
                   'inputSchema':schema(item['example']),
                   'outputSchema':{'type':'object','properties':{'studio':{'type':'string'},'engineVersion':{'type':'integer'},'mode':{'type':'string'},'inputSha256':{'type':'string'},'result':{'type':'object'},'limitations':{'type':'string'}},'required':['studio','engineVersion','mode','inputSha256','result','limitations'],'additionalProperties':False},
                   'annotations':dict(annotations)}
    return out

class RpcError(Exception):
    def __init__(self,code,message):self.code=code;super().__init__(message)

class MCPProServer:
    def __init__(self):
        self.lock=RLock()
        self.state='new'
        self.tools=definitions()
        self.names=sorted(self.tools)
        self.cursors={secrets.token_urlsafe(18):i for i in range(PAGE,len(self.names),PAGE)}
        self.by_offset={v:k for k,v in self.cursors.items()}
        self.audit=deque(maxlen=32)
        self.calls=0

    def _record(self,name,args,ok):
        self.calls+=1
        self.audit.append({'sequence':self.calls,'tool':name,'ok':ok,'inputSha256':hashlib.sha256(compact(args).encode()).hexdigest()})

    def _dispatch(self,method,params):
        if method=='initialize':
            if self.state!='new':raise RpcError(-32600,'Already initialized')
            client=params.get('clientInfo')
            if not isinstance(params.get('protocolVersion'),str) or not isinstance(params.get('capabilities'),dict) or not isinstance(client,dict) or any(not isinstance(client.get(k),str) or not client[k] or len(client[k])>128 for k in ('name','version')):
                raise RpcError(-32602,'Invalid initialize params')
            self.state='initialized'
            return {'protocolVersion':VERSION,'capabilities':CAPABILITIES,'serverInfo':{'name':'niko-mcp-pro','version':'1.0.0'},'instructions':'Local bounded computation only; no shell, arbitrary filesystem, network or automatic execution.'}
        if method=='ping':
            if params:raise RpcError(-32602,'Ping without parameters')
            return {}
        if self.state!='ready':raise RpcError(-32000,'Initialize first')
        if method=='tools/list':
            if set(params)-{'cursor'}:raise RpcError(-32602,'Invalid list params')
            offset=0
            if 'cursor' in params:
                cursor=params['cursor']
                if not isinstance(cursor,str) or cursor not in self.cursors:raise RpcError(-32602,'Invalid cursor')
                offset=self.cursors[cursor]
            result={'tools':[self.tools[n] for n in self.names[offset:offset+PAGE]]}
            if offset+PAGE<len(self.names):result['nextCursor']=self.by_offset[offset+PAGE]
            return result
        if method=='tools/call':
            if set(params)-{'name','arguments'} or not isinstance(params.get('name'),str) or params['name'] not in self.tools:
                raise RpcError(-32602,'Unknown tool or invalid params')
            name=params['name'];args=params.get('arguments',{})
            if not isinstance(args,dict) or len(compact(args))>MAX_REQUEST:raise RpcError(-32602,'Invalid arguments')
            if not name.startswith('studio.') and (set(args)!={'input'} or not isinstance(args['input'],str) or len(args['input'])>LIMIT):
                raise RpcError(-32602,'Invalid skill arguments')
            try:
                if name.startswith('studio.'):
                    structured=studio_run(name[7:],args)
                    result={'content':[{'type':'text','text':compact(structured)}],'structuredContent':structured,'isError':False}
                else:result={'content':[{'type':'text','text':transform(name,args['input'])}],'isError':False}
                if len(compact(result))>MAX_REPLY:raise ValueError('Result limit exceeded')
            except (ValueError,TypeError,KeyError,UnicodeError,RecursionError,OverflowError,ArithmeticError,OSError) as exc:
                result={'content':[{'type':'text','text':str(exc)[:1000]}],'isError':True}
            self._record(name,args,not result['isError'])
            return result
        if method=='resources/list':
            if params:raise RpcError(-32602,'Invalid resource cursor or params')
            return {'resources':[{'uri':uri,'name':name,'mimeType':'application/json'} for uri,(name,_) in RESOURCES.items()]}
        if method=='resources/templates/list':
            if params:raise RpcError(-32602,'Invalid params')
            return {'resourceTemplates':[]}
        if method=='resources/read':
            uri=params.get('uri')
            if set(params)!={'uri'} or not isinstance(uri,str) or uri not in RESOURCES:raise RpcError(-32602,'Resource not allowed')
            text=compact(RESOURCES[uri][1]())
            if len(text)>MAX_REPLY:raise RpcError(-32000,'Resource limit')
            return {'contents':[{'uri':uri,'mimeType':'application/json','text':text}]}
        raise RpcError(-32601,'Method not found')

    def handle(self,request):
        with self.lock:
            def error(ident,code,message):return {'jsonrpc':'2.0','id':ident,'error':{'code':code,'message':message}}
            if not isinstance(request,dict) or request.get('jsonrpc')!='2.0' or not isinstance(request.get('method'),str) or set(request)-{'jsonrpc','id','method','params'}:
                return error(None,-32600,'Invalid request')
            ident=request.get('id');method=request['method'];params=request.get('params',{})
            if 'id' in request and (type(ident) not in (str,int) or (isinstance(ident,str) and len(ident)>128) or (type(ident) is int and abs(ident)>2**53-1)):
                return error(None,-32600,'Invalid request ID')
            if 'id' not in request:
                if method=='notifications/initialized' and self.state=='initialized' and isinstance(params,dict) and not params:self.state='ready'
                return None
            if not isinstance(params,dict):return error(ident,-32602,'Invalid params')
            if '_meta' in params:
                if not isinstance(params['_meta'],dict):return error(ident,-32602,'Invalid metadata')
                params={k:v for k,v in params.items() if k!='_meta'}
            try:
                result=self._dispatch(method,params)
                reply={'jsonrpc':'2.0','id':ident,'result':result}
                if len(compact(reply))>MAX_REPLY:return error(ident,-32000,'Response limit')
                return reply
            except RpcError as exc:return error(ident,exc.code,str(exc))
            except (ValueError,TypeError,KeyError,UnicodeError,RecursionError,OverflowError,ArithmeticError):return error(ident,-32602,'Invalid params')
    def handle_text(self,raw):
        try:
            if not isinstance(raw,str) or len(raw)>MAX_REQUEST:raise ValueError('Request limit')
            return self.handle(parse_json(raw))
        except (ValueError,TypeError,UnicodeError,RecursionError,OverflowError):
            return {'jsonrpc':'2.0','id':None,'error':{'code':-32700,'message':'Parse error or request limit'}}

class MCPProClient:
    """Explicit local calls only. Validates correlation, capabilities and pagination."""
    def __init__(self,server=None):
        self.server=server if server is not None else MCPProServer()
        self.lock=RLock();self.seq=0
        reply=self.request('initialize',{'protocolVersion':VERSION,'capabilities':{},'clientInfo':{'name':'niko-android-pro','version':'1.0'}})
        if reply.get('protocolVersion')!=VERSION or not isinstance(reply.get('capabilities'),dict) or 'tools' not in reply['capabilities']:raise ValueError('MCP negotiation failed')
        self.capabilities=reply['capabilities']
        self.server.handle_text(compact({'jsonrpc':'2.0','method':'notifications/initialized'}))
    def request(self,method,params=None):
        with self.lock:
            self.seq+=1;ident=self.seq
            request={'jsonrpc':'2.0','id':ident,'method':method,'params':{} if params is None else params}
            reply=self.server.handle_text(compact(request))
            if not isinstance(reply,dict) or reply.get('jsonrpc')!='2.0' or type(reply.get('id')) is not int or reply['id']!=ident or ('error' in reply)==('result' in reply):raise ValueError('Invalid MCP response')
            if 'error' in reply:raise ValueError(reply['error']['message'])
            if not isinstance(reply['result'],dict):raise ValueError('Invalid MCP result')
            return reply['result']
    def list_tools(self):
        found={};cursor=None;seen=set()
        for _ in range(16):
            result=self.request('tools/list',{} if cursor is None else {'cursor':cursor})
            page=result.get('tools')
            if not isinstance(page,list):raise ValueError('Invalid tool page')
            for tool in page:
                if not isinstance(tool,dict) or not isinstance(tool.get('name'),str) or tool['name'] in found or len(found)>=512:raise ValueError('Invalid tool catalog')
                found[tool['name']]=tool
            if 'nextCursor' not in result:return list(found.values())
            cursor=result['nextCursor']
            if not isinstance(cursor,str) or cursor in seen:raise ValueError('Invalid pagination')
            seen.add(cursor)
        raise ValueError('Page limit')
    def call(self,name,args):return self.request('tools/call',{'name':name,'arguments':args})
    def resources(self):return self.request('resources/list')['resources']
    def read(self,uri):return self.request('resources/read',{'uri':uri})

def main():
    server=MCPProServer()
    while True:
        line=sys.stdin.buffer.readline(MAX_REQUEST*4+1)
        if not line:break
        if len(line)>MAX_REQUEST*4:break
        try:reply=server.handle_text(line.decode('utf-8'))
        except UnicodeError:reply={'jsonrpc':'2.0','id':None,'error':{'code':-32700,'message':'Invalid UTF-8'}}
        if reply is not None:print(compact(reply),flush=True)

if __name__=='__main__':main()
