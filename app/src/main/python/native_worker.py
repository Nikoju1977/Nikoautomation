"""Bounded, offline Python transformations. Never executes supplied code."""
import hashlib
import json
import sys

LIMIT=16000
ACTIONS={'normalize':'Nettoyer le texte','uppercase':'Majuscules','lowercase':'Minuscules','words':'Compter les mots','sha256':'Empreinte SHA-256','json':'Formater JSON','lines':'Trier les lignes','reverse':'Inverser le texte'}

def transform(action, value):
    if action not in ACTIONS or not isinstance(value,str) or len(value)>LIMIT:
        raise ValueError('Action ou entrée invalide')
    if action=='normalize': result=' '.join(value.split())
    elif action=='uppercase': result=value.upper()
    elif action=='lowercase': result=value.lower()
    elif action=='words': result=str(len(value.split()))
    elif action=='sha256': result=hashlib.sha256(value.encode()).hexdigest()
    elif action=='json': result=json.dumps(json.loads(value),ensure_ascii=False,indent=2,allow_nan=False)
    elif action=='lines': result='\n'.join(sorted(value.splitlines()))
    else: result=value[::-1]
    if len(result)>LIMIT: raise ValueError('Résultat trop volumineux')
    return result

def main():
    try:
        data=json.loads(sys.stdin.buffer.read(200000))
        print(json.dumps({'output':transform(data['action'],data['input'])},ensure_ascii=False))
    except (ValueError,TypeError,KeyError,RecursionError,UnicodeError) as e:
        print(str(e),file=sys.stderr); sys.exit(1)

if __name__=='__main__': main()
