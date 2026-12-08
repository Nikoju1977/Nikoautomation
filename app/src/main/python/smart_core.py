"""Conservative local routing and bounded, volatile cache for deterministic skills."""
from collections import OrderedDict
import hashlib
import threading
import time
from native_worker import ACTIONS, LIMIT, transform

class SmartCore:
    def __init__(self):
        self.cache=OrderedDict()
        self.lock=threading.Lock()
        self.calls=self.hits=self.failures=0
        self.duration_ns=0

    def run(self, action, value):
        # Never route unknown or ambiguous free-form instructions automatically.
        if not isinstance(action,str) or action not in ACTIONS or not isinstance(value,str) or len(value)>LIMIT:
            raise ValueError('Action ou entrée invalide')
        start=time.monotonic_ns()
        # Cache only selected non-sensitive numeric pure transformations. No text or secrets.
        cacheable=action in {'stats','sort_numbers','audio_delay','midi_pitch','db_gain','track_duration','shutter_angle','video_size','aspect_ratio','exposure_ev','unit_length','ohm','percent_change'}
        key=(action,hashlib.sha256(value.encode()).digest()) if cacheable else None
        with self.lock:
            self.calls+=1
            if key is not None and key in self.cache:
                self.hits+=1;self.cache.move_to_end(key);self.duration_ns+=time.monotonic_ns()-start
                return self.cache[key]
        try:result=transform(action,value)
        except Exception:
            with self.lock:self.failures+=1;self.duration_ns+=time.monotonic_ns()-start
            raise
        with self.lock:
            if key is not None:
                self.cache[key]=result;self.cache.move_to_end(key)
                while len(self.cache)>16:self.cache.popitem(last=False)
            self.duration_ns+=time.monotonic_ns()-start
        return result

    def stats(self):
        with self.lock:
            return {'calls':self.calls,'hits':self.hits,'failures':self.failures,'cached':len(self.cache),'total_ms':round(self.duration_ns/1e6,3),'persistent':False}

def direct_route(prompt):
    if not isinstance(prompt,str) or not 1<=len(prompt.strip())<=400:raise ValueError('Mission invalide')
    key=prompt.strip().casefold()
    return {'action':key if key in ACTIONS else None,'requires_confirmation':True,'mode':'direct' if key in ACTIONS else 'llm_or_manual'}
