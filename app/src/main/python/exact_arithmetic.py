"""Exact, bounded, offline binary arithmetic. No eval, no LLM, no I/O."""
import re
from fractions import Fraction

_NUMBER = r"[+-]?[0-9]{1,16}(?:[.,][0-9]{1,12})?"
_EXPR = re.compile(r"\s*(" + _NUMBER + r")\s*([+\-*/×÷])\s*(" + _NUMBER + r")\s*", re.ASCII)

def calculate(expression):
    if not isinstance(expression,str) or not 1 <= len(expression) <= 96:
        raise ValueError("Expression invalide")
    match = _EXPR.fullmatch(expression)
    if not match:
        raise ValueError("Saisir deux nombres et un opérateur +, -, × ou ÷")
    left, op, right = match.groups()
    a, b = Fraction(left.replace(",", ".")), Fraction(right.replace(",", "."))
    if op == "+":
        result = a + b
    elif op == "-":
        result = a - b
    elif op in ("*", "×"):
        result = a * b
    else:
        if b == 0:
            raise ValueError("Division par zéro")
        result = a / b
    return {"result": str(result), "numerator": str(result.numerator),
            "denominator": str(result.denominator), "mode": "exact_rational",
            "llm_used": False}
