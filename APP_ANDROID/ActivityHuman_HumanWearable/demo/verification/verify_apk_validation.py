"""Compile actual APK updater and exercise identity/version/signature validation via PackageManager boundary."""
from pathlib import Path
import subprocess,tempfile
source=Path(__file__).resolve().parents[1]/'app/src/main/java/com/ssalab/logger/ui/update/ApkUpdater.java'
stubs={
'android/net/Uri.java':'package android.net;public class Uri {}',
'android/os/Build.java':'package android.os;public class Build {public static class VERSION {public static int SDK_INT=35;}}',
'android/content/pm/Signature.java':'package android.content.pm;public class Signature {public final String s;public Signature(String v){s=v;}public boolean equals(Object o){return o instanceof Signature&&s.equals(((Signature)o).s);}public int hashCode(){return s.hashCode();}}',
'android/content/pm/SigningInfo.java':'package android.content.pm;public class SigningInfo {public Signature[] signatures;public SigningInfo(Signature[] s){signatures=s;}public Signature[] getApkContentsSigners(){return signatures;}}',
'android/content/pm/PackageInfo.java':'package android.content.pm;public class PackageInfo {public String packageName;public long version;public Signature[] signatures;public SigningInfo signingInfo;}',
'android/content/pm/PackageManager.java':'package android.content.pm;public class PackageManager {public static final int GET_SIGNATURES=1,GET_SIGNING_CERTIFICATES=2;public PackageInfo installed,incoming;public PackageInfo getPackageInfo(String p,int f){return installed;}public PackageInfo getPackageArchiveInfo(String p,int f){return incoming;}}',
'android/content/ContentResolver.java':'package android.content;public class ContentResolver {public java.io.InputStream openInputStream(android.net.Uri uri){return null;}}',
'android/content/Context.java':'package android.content;public class Context {public final android.content.pm.PackageManager pm=new android.content.pm.PackageManager();public Context getApplicationContext(){return this;}public android.content.pm.PackageManager getPackageManager(){return pm;}public String getPackageName(){return "com.ssalab.logger";}public java.io.File getCacheDir(){return new java.io.File("/tmp");}public ContentResolver getContentResolver(){return new ContentResolver();}}',
'androidx/core/content/pm/PackageInfoCompat.java':'package androidx.core.content.pm;public class PackageInfoCompat {public static long getLongVersionCode(android.content.pm.PackageInfo p){return p.version;}}',
'ApkTest.java':'''import android.content.*;import android.content.pm.*;import android.os.*;import com.ssalab.logger.ui.update.ApkUpdater;
public class ApkTest {
static int checks;static PackageInfo pkg(String name,long version,String key){PackageInfo p=new PackageInfo();p.packageName=name;p.version=version;p.signatures=new Signature[]{new Signature(key)};p.signingInfo=new SigningInfo(p.signatures);return p;}
static void check(Context c,boolean pass)throws Exception{checks++;try{ApkUpdater.validate(c,new java.io.File("test.apk"));if(!pass)throw new AssertionError("Accepted invalid APK");}catch(java.io.IOException e){if(pass)throw new AssertionError(e);}}
public static void main(String[]args)throws Exception{Context c=new Context();c.pm.installed=pkg(c.getPackageName(),19,"publisher");c.pm.incoming=pkg(c.getPackageName(),20,"publisher");check(c,true);
c.pm.incoming=pkg("other.app",20,"publisher");check(c,false);c.pm.incoming=pkg(c.getPackageName(),20,"different");check(c,false);c.pm.incoming=pkg(c.getPackageName(),19,"publisher");check(c,false);c.pm.incoming=pkg(c.getPackageName(),18,"publisher");check(c,false);c.pm.incoming=null;check(c,false);
Build.VERSION.SDK_INT=23;c.pm.incoming=pkg(c.getPackageName(),20,"publisher");check(c,true);c.pm.incoming=pkg(c.getPackageName(),20,"different");check(c,false);c.pm.incoming.signatures=null;check(c,false);
System.out.println("PASS: "+checks+" APK package/version/signature checks (simulated PackageManager)");}}
'''}
with tempfile.TemporaryDirectory() as tmp:
 root=Path(tmp)
 for name,body in stubs.items():
  p=root/name;p.parent.mkdir(parents=True,exist_ok=True);p.write_text(body)
 subprocess.run(['java','com.sun.tools.javac.Main','-d',str(root/'classes'),*map(str,root.rglob('*.java')),str(source)],check=True)
 subprocess.run(['java','-cp',str(root/'classes'),'ApkTest'],check=True)
