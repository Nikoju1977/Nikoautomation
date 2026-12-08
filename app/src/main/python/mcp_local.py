"""Bounded MCP 2025-11-25 JSON-RPC tool server; in-process or stdio.
No network, shell, arbitrary file access or automatic approval.
"""
import json
import sys
from native_worker import catalog, transform, LIMIT

VERSION='2025-11-25'
MAX_REQUEST=120000
TOOLS={s['id']:s for s in catalog()}

class MCPServer:
    def __init__(self):
        self.initialized=False
        self.ready=False

    def handle(self, request):
        ident=request.get('id') if isinstance(request,dict) else None
        def error(code,message):return {'jsonrpc':'2.0','id':ident,'error':{'code':code,'message':message}}
        def result(value):return {'jsonrpc':'2.0','id':ident,'result':value}
        if not isinstance(request,dict) or request.get('jsonrpc')!='2.0' or not isinstance(request.get('method'),str):return error(-32600,'Invalid Request')
        if 'id' in request and (type(ident) not in (str,int) or (isinstance(ident,str) and len(ident)>128)):return error(-32600,'Invalid request ID')
        method=request['method'];params=request.get('params',{})
        if not isinstance(params,dict):return error(-32602,'Invalid params')
        if 'id' not in request:
            if method=='notifications/initialized' and self.initialized:self.ready=True
            return None
        if method=='initialize':
            if self.initialized:return error(-32600,'Already initialized')
            if not isinstance(params.get('protocolVersion'),str) or not isinstance(params.get('clientInfo'),dict) or not isinstance(params.get('capabilities'),dict):return error(-32602,'Invalid initialize params')
            self.initialized=True
            return result({'protocolVersion':VERSION,'capabilities':{'tools':{'listChanged':False}},'serverInfo':{'name':'niko-local-skills','version':'1.0.0'},'instructions':'Local bounded transforms. Inputs must be supplied explicitly. No shell, filesystem or network.'})
        if method=='ping':return result({})
        if not self.ready:return error(-32000,'Initialize first')
        if method=='tools/list':
            if params:return error(-32602,'No pagination required')
            return result({'tools':[{'name':name,'description':s['label']+' — '+s['description'],'inputSchema':{'type':'object','properties':{'input':{'type':'string','maxLength':LIMIT}},'required':['input'],'additionalProperties':False},'annotations':{'readOnlyHint':True,'destructiveHint':False,'idempotentHint':True,'openWorldHint':False}} for name,s in TOOLS.items()]})
        if method=='tools/call':
            name=params.get('name');args=params.get('arguments')
            if not isinstance(name,str) or name not in TOOLS:return error(-32602,'Unknown tool')
            if not isinstance(args,dict) or set(args)!={'input'} or not isinstance(args['input'],str) or len(args['input'])>LIMIT:return error(-32602,'Invalid arguments')
            try:return result({'content':[{'type':'text','text':transform(name,args['input'])}],'isError':False})
            except (ValueError,TypeError,KeyError,UnicodeError,RecursionError) as e:return result({'content':[{'type':'text','text':str(e)}],'isError':True})
        return error(-32601,'Method not found')

    def handle_text(self, raw):
        try:
            if not isinstance(raw,str) or len(raw)>MAX_REQUEST:raise ValueError('Request limit')
            request=json.loads(raw,parse_constant=lambda _:(_ for _ in ()).throw(ValueError('Invalid constant')))
            return self.handle(request)
        except (ValueError,RecursionError):return {'jsonrpc':'2.0','id':None,'error':{'code':-32700,'message':'Parse error or request limit'}}

class LocalMCPClient:
    """In-process transport. The native UI explicitly calls tools; no LLM auto-execution."""
    def __init__(self):
        self.server=MCPServer()
        self.seq=0
        self.request('initialize',{'protocolVersion':VERSION,'capabilities':{},'clientInfo':{'name':'niko-android','version':'1.0'}})
        self.server.handle({'jsonrpc':'2.0','method':'notifications/initialized'})
    def request(self,method,params=None):
        self.seq+=1
        reply=self.server.handle({'jsonrpc':'2.0','id':self.seq,'method':method,'params':params or {}})
        if 'error' in reply:raise ValueError(reply['error']['message'])
        return reply['result']
    def list_tools(self):return self.request('tools/list')['tools']
    def call(self,name,value):return self.request('tools/call',{'name':name,'arguments':{'input':value}})

def main():
    server=MCPServer()
    while True:
        raw=sys.stdin.buffer.readline(MAX_REQUEST*4+1)
        if not raw:break
        if len(raw)>MAX_REQUEST*4:break
        try:reply=server.handle_text(raw.decode('utf-8'))
        except UnicodeError:reply={'jsonrpc':'2.0','id':None,'error':{'code':-32700,'message':'Invalid UTF-8'}}
        if reply is not None:print(json.dumps(reply,ensure_ascii=False,separators=(',',':')),flush=True)
if __name__=='__main__':main()
