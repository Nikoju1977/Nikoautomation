"""Compare pooled 768-dimensional JEPA embeddings, offline."""
import argparse
import json
import math
from pathlib import Path

DIM = 768
MIN_COSINE = 0.999

def load_vector(path):
    with Path(path).open('rb') as f:
        data = f.read(65537)
    if len(data) > 65536:
        raise ValueError('Vector file too large')
    vector = json.loads(data)
    if not isinstance(vector, list) or len(vector) != DIM:
        raise ValueError('Expected exactly 768 components')
    if any(type(x) not in (int, float) or not math.isfinite(x) or abs(x) > 1e6 for x in vector):
        raise ValueError('Invalid component')
    return vector

def compare(actual, reference):
    a, b = load_vector(actual), load_vector(reference)
    na, nb = math.hypot(*a), math.hypot(*b)
    if na == 0 or nb == 0:
        raise ValueError('Zero norm')
    cosine = math.fsum((x/na)*(y/nb) for x,y in zip(a,b))
    return min(1.0, max(-1.0, cosine))

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('actual')
    parser.add_argument('reference')
    args = parser.parse_args()
    try:
        cosine = compare(args.actual, args.reference)
        passed = cosine >= MIN_COSINE
        print(json.dumps({'cosine': cosine, 'threshold': MIN_COSINE, 'passed': passed}))
        return 0 if passed else 1
    except (ValueError, OSError, OverflowError) as error:
        print(json.dumps({'passed': False, 'error': str(error)}))
        return 2

if __name__ == '__main__':
    raise SystemExit(main())
