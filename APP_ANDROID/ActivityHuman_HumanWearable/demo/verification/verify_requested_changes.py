"""Validate language switching, protocol-safe custom codes and resource integrity without Android SDK."""
from pathlib import Path
import re, subprocess, tempfile, xml.etree.ElementTree as ET
project=Path(__file__).resolve().parents[1]
main=project/'app/src/main'
java=main/'java/com/ssalab/logger'
for xml in (main/'res').rglob('*.xml'): ET.parse(xml)
vi={e.attrib['name']:e.text for e in ET.parse(main/'res/values/strings.xml').getroot()}
en={e.attrib['name']:e.text for e in ET.parse(main/'res/values-en/strings.xml').getroot()}
assert vi.keys()==en.keys()
for xml in (main/'res').glob('layout*/*.xml'):
    assert all(name in vi for name in re.findall(r'@string/(\w+)',xml.read_text()))
assert all(not any(ord(c)>127 and c.isalpha() for c in text) for key,text in en.items() if key!='app_name'), 'Vietnamese text in English resources'
with tempfile.TemporaryDirectory() as folder:
    root=Path(folder)
    (root/'LocaleListCompat.java').write_text('''package androidx.core.os;
public class LocaleListCompat {
 private final String tag; public LocaleListCompat(String tag){this.tag=tag;}
 public boolean isEmpty(){return tag.isEmpty();}
 public java.util.Locale get(int index){return java.util.Locale.forLanguageTag(tag);}
}''')
    (root/'AppCompatDelegate.java').write_text('''package androidx.appcompat.app;
public class AppCompatDelegate {
 public static String language="vi";
 public static androidx.core.os.LocaleListCompat getApplicationLocales(){return new androidx.core.os.LocaleListCompat(language);}
}''')
    (root/'RequestedChangesTest.java').write_text('''import com.ssalab.logger.ui.AppText;
import com.ssalab.logger.data.CollectionActionCode;
public class RequestedChangesTest {
 static void check(boolean ok){if(!ok)throw new AssertionError();}
 public static void main(String[] args){
  check(AppText.t("Thu dữ liệu").equals("Thu dữ liệu"));
  androidx.appcompat.app.AppCompatDelegate.language="en";
  check(AppText.t("Thu dữ liệu").equals("Data collection"));
  check(AppText.t("Leo thang").equals("Ladder climbing"));
  check(AppText.t("Walking").equals("Walking"));
  check(AppText.t("DATASET,Cycling,100").equals("DATASET,Cycling,100"));
  check(AppText.english("Đi bộ").equals("Walking"));
  androidx.appcompat.app.AppCompatDelegate.language="vi";
  check(AppText.t("Thu dữ liệu").equals("Thu dữ liệu"));
  for(String code:new String[]{"Cycling","PushUp","Side_Step","A"})check(CollectionActionCode.isNewCode(code));
  for(String code:new String[]{"","Walking","walk","run","Transition","LowCrawl","Fall","Cycling,100","X\\nSTOP","../file","1Action","Đi","A".repeat(33)})check(!CollectionActionCode.isNewCode(code));
  check(CollectionActionCode.isNewCode("A".repeat(32)));
  System.out.println("PASS: language round-trip, activity names, unchanged BLE commands and custom-code boundaries");
 }
}''')
    sources=list(root.glob('*.java'))+[java/'ui/AppText.java',java/'data/CollectionActionCode.java',java/'data/ActivityStateFilter.java',java/'data/RecognitionResult.java']
    subprocess.run(['java','com.sun.tools.javac.Main','-encoding','UTF-8','-d',str(root),*map(str,sources)],check=True)
    subprocess.run(['java','-cp',str(root),'RequestedChangesTest'],check=True)
print(f'PASS: XML resources parse, {len(vi)} matching VI/EN resources, no dangling string references')
