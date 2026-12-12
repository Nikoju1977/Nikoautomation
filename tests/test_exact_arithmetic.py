import unittest
from fractions import Fraction
from exact_arithmetic import calculate

class ExactArithmeticTests(unittest.TestCase):
    def test_exact(self):
        for expression, expected in [
            ("2 + 2","4"),("0.1+0.2","3/10"),("1/3","1/3"),
            ("2,5×4","10"),("-3 - -2","-1"),("7÷2","7/2"),
            ("9999999999999999*9999999999999999","99999999999999980000000000000001"),
            ("0 / -4","0")]:
            with self.subTest(expression=expression):
                r=calculate(expression)
                self.assertEqual(expected,r["result"])
                self.assertEqual(Fraction(expected),Fraction(int(r["numerator"]),int(r["denominator"])))
                self.assertFalse(r["llm_used"])
    def test_reject(self):
        for expression in ["",None,2,"1/0","1/-0.0","2**3","2+3+4","1e5+2","2;3",
                           "1+2\n3", "__import__('os')", "9"*97+"+1","1,2.3+4",
                           "12345678901234567+1","0.1234567890123+1"]:
            with self.subTest(expression=expression):
                with self.assertRaises(ValueError):calculate(expression)

if __name__=="__main__":unittest.main()
