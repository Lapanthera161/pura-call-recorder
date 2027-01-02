# // TEST: check packaged Android labels and all keys in both UI dictionaries.
from pathlib import Path
import re, xml.etree.ElementTree as ET
root=Path(__file__).resolve().parents[2]
def src(p):return (root/p).read_text('utf-8-sig')
ns='{http://schemas.android.com/apk/res/android}'
app=ET.fromstring(src('single/AndroidManifest.xml')).find('application')
assert app.get(ns+'localeConfig')=='@xml/pura_locales'
assert {n.get(ns+'name') for n in ET.fromstring(src('res/xml/pura_locales.xml'))}=={'en','ru'}
labels={n.get(ns+'label') for n in app.iter() if n.get(ns+'label')}
for folder in ['values','values-ru']:
    strings=ET.fromstring(src('res/'+folder+'/pura_recorder_access.xml'))
    assert labels <= {'@string/'+s.get('name') for s in strings}
    assert all(bool(re.search('[А-Яа-яЁё]',v.text))==(folder=='values-ru') for v in strings)
assert 'setApplicationLocales(' in src('single/src/SettingsHub.java')
assert (root/'res/drawable/pura_globe.xml').is_file()
print("PASS: localized Android system labels and language selector")

# // TEST: unlisted labels must not silently fall back to Russian in an English UI.
def literals(code):
    return {v for line in code.splitlines() if not line.strip().startswith('//')
            for v in re.findall(r'"((?:[^"\\]|\\.)*)"',line) if re.search('[а-яА-ЯёЁ]',v)}
def keys(block):
    rows=re.findall(r'case "((?:[^"\\]|\\.)*)":\s*return "((?:[^"\\]|\\.)*)";',block)
    assert rows and all(value and not re.search('[а-яА-ЯёЁ]',value) for _,value in rows)
    return {key for key,_ in rows}
java=src('src/UiText.java')
shared=next(line for line in src('single/Build.ps1').splitlines() if line.startswith('$java+='))
files=list((root/'single/src').glob('*.java'))+[root/'src'/(n+'.java') for n in re.findall("'([A-Za-z0-9]+)'",shared) if n!='UiText']
# Russian lexical rules describe the input audio, not the UI.
files.extend(p for p in (root/'single/asr').glob('*.java') if p.stem not in {'CallDates','CallNotes','Punctuation'})
used=set().union(*(literals(src(p)) for p in files))
assert used-keys(java)=={'Русский',' г.','на связи'},used-keys(java)
# // TEST: keep the English setup instruction within four lines on the reference phone.
parts=re.findall(r'return "([^"]*(?:internal storage|Pura catalog stores)[^"]*)";',java)
assert len(parts)==2 and len(''.join(parts))<=191,parts
cs=src('windows/PuraStart.cs')
body,rest=cs.split('internal static class StartLanguage',1)
lang,ui=rest.split('// Real buttons retain',1)
assert literals(body+ui)-keys(lang)=={'Русский'},literals(body+ui)-keys(lang)
print("PASS: complete UI dictionaries, English call folder hint")
