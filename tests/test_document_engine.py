import hashlib,io,json,sys,tempfile,unittest,zipfile
from pathlib import Path
sys.path.insert(0,str(Path(__file__).resolve().parents[1]/'app/src/main/python'))
from document_engine import extract,NS
from file_inbox import FileInbox
from android_bridge import Bridge

def package(entries):
    b=io.BytesIO()
    with zipfile.ZipFile(b,'w',zipfile.ZIP_DEFLATED) as z:
        for name,value in entries.items():z.writestr(name,value)
    return b.getvalue()
def ct(part,kind):
    return '<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Override PartName="/'+part+'" ContentType="application/vnd.openxmlformats-officedocument.'+kind+'"/></Types>'
def word(text):
    return package({'[Content_Types].xml':ct('word/document.xml','wordprocessingml.document.main+xml'),'word/document.xml':f'<w:document xmlns:w="{NS["w"]}"><w:body><w:p><w:r><w:t>{text}</w:t></w:r></w:p></w:body></w:document>'})
def odf(kind,body):
    ns=' '.join(f'xmlns:{k}="{NS[k]}"' for k in ('office','text','draw','table'))
    return package({'mimetype':'application/vnd.oasis.opendocument.'+kind,'content.xml':f'<office:document-content {ns}><office:body><office:{kind}>{body}</office:{kind}></office:body></office:document-content>'})
class Documents(unittest.TestCase):
    def setUp(self):
        self.temp=tempfile.TemporaryDirectory();self.root=Path(self.temp.name);self.inbox=FileInbox(self.root/'inbox');self.n=0
    def tearDown(self):self.temp.cleanup()
    def deposit(self,raw,fmt):
        self.n+=1;ident=f'{self.n:032x}';folder=self.inbox.root/ident;folder.mkdir()
        (folder/'payload').write_bytes(raw)
        (folder/'meta').write_text(f'fixture.{fmt}\napplication/octet-stream\n{len(raw)}\n{hashlib.sha256(raw).hexdigest()}\n')
        return ident
    def run_format(self,raw,fmt,expected):
        ident=self.deposit(raw,fmt);r=extract(self.inbox,ident,fmt)
        self.assertIn(expected,r['text']);self.assertFalse(r['truncated']);self.assertTrue(r['originalPreserved']);self.assertFalse(r['formulasEvaluated'])
        self.assertEqual((self.inbox.root/ident/'payload').read_bytes(),raw)
        return r
    def test_docx_and_bridge(self):
        raw=word('Bonjour &amp; cinéma');r=self.run_format(raw,'docx','Bonjour & cinéma')
        ident=self.deposit(raw,'docx');bridge=Bridge(self.root)
        self.assertEqual(json.loads(bridge.extract_document(ident,'docx')),r)
    def test_pptx(self):
        p,a=NS['p'],NS['a']
        data=package({'[Content_Types].xml':ct('ppt/presentation.xml','presentationml.presentation.main+xml'),'ppt/presentation.xml':f'<p:presentation xmlns:p="{p}"/>','ppt/slides/slide2.xml':f'<p:sld xmlns:p="{p}" xmlns:a="{a}"><a:p><a:r><a:t>Deux</a:t></a:r></a:p></p:sld>','ppt/slides/slide1.xml':f'<p:sld xmlns:p="{p}" xmlns:a="{a}"><a:p><a:r><a:t>Un</a:t></a:r></a:p></p:sld>'})
        self.run_format(data,'pptx','[Diapositive fichier 1]\nUn\n[Diapositive fichier 2]\nDeux')
    def test_xlsx(self):
        s=NS['s'];raw=package({'[Content_Types].xml':ct('xl/workbook.xml','spreadsheetml.sheet.main+xml'),'xl/workbook.xml':f'<workbook xmlns="{s}"/>','xl/sharedStrings.xml':f'<sst xmlns="{s}"><si><t>Nom</t></si></sst>','xl/worksheets/sheet1.xml':f'<worksheet xmlns="{s}"><sheetData><row><c r="A1" t="s"><v>0</v></c><c r="B1"><f>1+2</f><v>3</v></c><c r="C1" t="inlineStr"><is><t>Valeur</t></is></c></row></sheetData></worksheet>'})
        self.run_format(raw,'xlsx','A1\tNom\nB1\t[valeur en cache : 3]\nC1\tValeur')
    def test_odt(self):
        self.run_format(odf('text','<text:h>Titre</text:h><text:p>Un<text:s text:c="2"/>deux</text:p>'),'odt','Titre\nUn  deux')
    def test_odp(self):
        self.run_format(odf('presentation','<draw:page><text:p>Slide</text:p></draw:page>'),'odp','[Diapositive 1]\nSlide')
    def test_ods(self):
        self.run_format(odf('spreadsheet','<table:table><table:table-row table:number-rows-repeated="100000"><table:table-cell table:number-columns-repeated="999999"><text:p>Cellule</text:p></table:table-cell></table:table-row></table:table>'),'ods','Cellule [répété 999999]\n[ligne répétée 100000]')
    def test_guards(self):
        bad=package({'[Content_Types].xml':ct('word/document.xml','wordprocessingml.document.main+xml'),'word/document.xml':'<!DOCTYPE doc [<!ENTITY x SYSTEM "file:///etc/passwd">]><doc>&x;</doc>'})
        for raw,fmt in [(bad,'docx'),(word('x'),'pptx'),(b'not zip','docx'),(package({'../evil':'x'}),'docx'),(package({'x':'a'*(33*1024*1024)}),'docx')]:
            with self.subTest(fmt=fmt):
                with self.assertRaises(ValueError):extract(self.inbox,self.deposit(raw,fmt),fmt)
        ident=self.deposit(word('x'),'docx')
        with self.assertRaises(ValueError):extract(self.inbox,'../../','docx')
        with self.assertRaises(ValueError):extract(self.inbox,ident,'pdf')
        (self.inbox.root/ident/'payload').write_bytes(b'x')
        with self.assertRaises(ValueError):extract(self.inbox,ident,'docx')
    def test_preview_truncated(self):
        r=extract(self.inbox,self.deposit(word('a'*17000),'docx'),'docx')
        self.assertTrue(r['truncated']);self.assertEqual(len(r['text']),16000)
if __name__=='__main__':unittest.main()
