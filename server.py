#!/usr/bin/env python3
"""Local dashboard. No cloud calls, no installation of images, no shell execution."""
import argparse, hmac, json, os, secrets, shutil, socket, ssl, subprocess, sys, threading, time
from collections import deque
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from urllib.parse import urlsplit
import local_automation as launcher

ROOT=Path(__file__).resolve().parent
WEB=ROOT/'web'
ACTIONS={'start','test','stop'}
COLORS=['#f39a44','#70d4c8','#aebf63','#ac90dd','#db7386','#e1b45d','#6ca9de','#c7a2d9','#82ab70','#d58d68']
class Cockpit:
    def __init__(self):
        self.lock=threading.Lock(); self.logs=deque(maxlen=80); self.busy=False; self.results={}; self.last_status=None
    def log(self, tool, action, ok, output):
        item={'time':time.strftime('%H:%M:%S'),'tool':tool,'action':action,'ok':ok,'output':output[:3000]}
        with self.lock:
            self.logs.appendleft(item); self.results[tool]=item
        return item
    def status(self):
        running=set(); error=None; available=bool(shutil.which('docker'))
        if available:
            try:
                # Local daemon only. Timeouts bound dashboard reads.
                if os.environ.get('DOCKER_HOST') or os.environ.get('DOCKER_CONTEXT'): raise RuntimeError('Contexte Docker distant ou imposé refusé')
                env=subprocess.run(['docker','context','inspect','--format','{{.Endpoints.docker.Host}}'],capture_output=True,text=True,timeout=4,check=True).stdout.strip()
                if not env.startswith(('unix://','npipe://')): raise RuntimeError('Docker distant refusé')
                output=subprocess.run(['docker','ps','--filter','label='+launcher.LABEL,'--format','{{.Names}}'],capture_output=True,text=True,timeout=4,check=True).stdout.splitlines()
                running=set(output)
            except (OSError,subprocess.SubprocessError,RuntimeError) as e: error=str(e)[:250]
        else: error='Docker absent sur cet ordinateur.'
        with self.lock:
            return {'docker':available and error is None,'error':error,'busy':self.busy,'tools':[{'id':k,'name':k if k!='trigger' else 'trigger.dev','repo':v[0],'guide':v[1],'direct':k in launcher.DIRECT,'state':('configuration' if k not in launcher.DIRECT else 'inconnu' if error else 'actif' if launcher.name(k) in running else 'ancien' if 'niko-local-'+k in running else 'arrêté'),'color':COLORS[i],'last':self.results.get(k)} for i,(k,v) in enumerate(launcher.CATALOG.items())], 'logs':list(self.logs),'budget':{'limit':0,'external_billing_verified':False}}
    def execute(self, steps):
        if not isinstance(steps,list) or not 1<=len(steps)<=12: raise ValueError('1 à 12 étapes requises')
        for step in steps:
            if not isinstance(step,dict) or set(step)!={'tool','action'} or not isinstance(step['tool'],str) or not isinstance(step['action'],str) or step['tool'] not in launcher.DIRECT or step['action'] not in ACTIONS: raise ValueError('Étape non autorisée ou moteur non configuré')
        with self.lock:
            if self.busy: raise RuntimeError('Une exécution est déjà en cours')
            self.busy=True
        results=[]
        try:
            for step in steps:
                tool,action=step['tool'],step['action']
                # Test only managed local engines; do not probe unrelated local servers.
                state=self.status()
                entry=next(t for t in state['tools'] if t['id']==tool)
                if not state['docker'] or (action=='test' and entry['state']!='actif'):
                    results.append(self.log(tool,action,False,state['error'] or 'Démarrer le conteneur sécurisé avant le test.')); break
                try:
                    p=subprocess.run([sys.executable,str(ROOT/'local_automation.py'),action,tool],cwd=ROOT,capture_output=True,text=True,timeout=120)
                    result=self.log(tool,action,p.returncode==0,(p.stdout+'\n'+p.stderr).strip() or f'Code retour {p.returncode}')
                except (OSError,subprocess.SubprocessError) as e: result=self.log(tool,action,False,str(e))
                results.append(result)
                if not result['ok']: break
            return {'ok':all(x['ok'] for x in results),'results':results}
        finally:
            with self.lock: self.busy=False

class Handler(BaseHTTPRequestHandler):
    def send_data(self, code, body, mime='application/json'):
        if mime=='application/json': body=json.dumps(body,ensure_ascii=False).encode()
        self.send_response(code); self.send_header('Content-Type',mime); self.send_header('Content-Length',str(len(body))); self.send_header('Cache-Control','no-store'); self.send_header('X-Content-Type-Options','nosniff'); self.send_header('Referrer-Policy','no-referrer'); self.send_header('Content-Security-Policy',"default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data:; connect-src 'self'; object-src 'none'; frame-ancestors 'none'; base-uri 'none'"); self.end_headers(); self.wfile.write(body)
    def authorized(self):
        token=self.headers.get('Authorization','')
        if not hmac.compare_digest(token,'Bearer '+self.server.token):
            self.send_data(401,{'error':'Code d’accès requis'}); return False
        return True
    def do_GET(self):
        path=urlsplit(self.path).path
        if path=='/api/status':
            if self.authorized(): self.send_data(200,self.server.cockpit.status())
            return
        files={'/':('index.html','text/html; charset=utf-8'),'/app.js':('app.js','application/javascript'),'/style.css':('style.css','text/css'),'/manifest.json':('manifest.json','application/manifest+json'),'/sw.js':('sw.js','application/javascript'),'/icon.svg':('icon.svg','image/svg+xml'),'/icon-192.png':('icon-192.png','image/png'),'/icon-512.png':('icon-512.png','image/png')}
        if path not in files: self.send_data(404,{'error':'Introuvable'}); return
        file,mime=files[path]; self.send_data(200,(WEB/file).read_bytes(),mime)
    def do_POST(self):
        if urlsplit(self.path).path!='/api/run': self.send_data(404,{'error':'Introuvable'}); return
        if not self.authorized(): return
        if self.headers.get('Origin') not in (None,self.server.origin) and self.headers.get('Origin')!=f'{self.server.scheme}://{self.headers.get("Host", "")}': self.send_data(403,{'error':'Origine refusée'}); return
        try:
            length=int(self.headers.get('Content-Length','0'))
            if not 0<length<=8192: raise ValueError('Taille de requête invalide')
            data=json.loads(self.rfile.read(length)); result=self.server.cockpit.execute(data.get('steps') if isinstance(data,dict) else None); self.send_data(200,result)
        except (ValueError,TypeError) as e: self.send_data(400,{'error':str(e)})
        except RuntimeError as e: self.send_data(409,{'error':str(e)})
    def log_message(self, fmt,*args): pass # avoid leaking access data

def make_server(host,port,token,cockpit=None,cert=None,key=None):
    server=ThreadingHTTPServer((host,port),Handler); server.token=token; server.cockpit=cockpit or Cockpit(); server.scheme='https' if cert else 'http'; server.origin=f'{server.scheme}://{host}:{server.server_port}'
    if cert:
        context=ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER); context.load_cert_chain(cert,key); server.socket=context.wrap_socket(server.socket,server_side=True)
    return server

def main():
    p=argparse.ArgumentParser(description=__doc__); p.add_argument('--lan',action='store_true',help='Autoriser le téléphone sur le réseau Wi-Fi local de confiance'); p.add_argument('--port',type=int,default=8765); p.add_argument('--cert'); p.add_argument('--key'); args=p.parse_args()
    if bool(args.cert)!=bool(args.key): p.error('--cert et --key sont nécessaires ensemble')
    token=secrets.token_urlsafe(24); server=make_server('0.0.0.0' if args.lan else '127.0.0.1',args.port,token,cert=args.cert,key=args.key)
    print(f'Nikoautomation : {server.scheme}://127.0.0.1:{server.server_port}\nCode de session : {token}',flush=True)
    if args.lan:
        try:
            addresses=sorted(set(socket.gethostbyname_ex(socket.gethostname())[2])-{'127.0.0.1'})
            for ip in addresses: print(f'Téléphone : {server.scheme}://{ip}:{server.server_port}',flush=True)
        except OSError: pass
        print('Utiliser l’adresse IPv4 Wi-Fi du PC. Ne pas ouvrir ce port sur Internet.'+(' HTTP non chiffré : Wi-Fi privé seulement.' if not args.cert else ''),flush=True)
    try: server.serve_forever()
    except KeyboardInterrupt: pass
    finally: server.server_close()
if __name__=='__main__': main()
