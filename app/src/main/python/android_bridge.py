"""Private WebView bridge. Local Ollama loopback only; no shell or arbitrary Python execution."""
import json
from pathlib import Path
from native_backend import NativeCockpit
from ollama_local import OllamaJobs

class Bridge:
    def __init__(self, private_dir):
        root=Path(private_dir)
        root.mkdir(parents=True,exist_ok=True)
        self.engine=NativeCockpit(root/'native-v3.sqlite3')
        self.ollama=OllamaJobs(root)
    def request(self, path, body=''):
        try:
            if not isinstance(path,str) or not isinstance(body,str) or len(body)>1200000:
                raise ValueError('Requête invalide')
            if path=='/api/ollama/models' and not body:
                result=self.ollama.models()
            elif path=='/api/ollama/job' and not body:
                result=self.ollama.snapshot()
            elif path=='/api/ollama/generate' and body:
                result=self.ollama.start(json.loads(body))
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
