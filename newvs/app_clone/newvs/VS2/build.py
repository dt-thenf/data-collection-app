from pathlib import Path
from zipfile import ZipFile
import os, subprocess, shutil, tempfile

root = Path(__file__).resolve().parent
os.chdir(root)
jdk = Path.home()/'.jdks/ms-17.0.21.1/bin'
sdk = Path(os.environ['LOCALAPPDATA'])/'Android/Sdk'
bt = sdk/'build-tools/35.0.0'
android = sdk/'platforms/android-36/android.jar'
key = Path.home()/'.android/debug.keystore'
tool = Path('E:/android/.devtools/apk/apktool.jar')
os.environ['JAVA_HOME'] = str(jdk.parent)
def run(*cmd):
    subprocess.run(list(map(str,cmd)),check=True)

out = root/'out'
out.mkdir(exist_ok=True)
with tempfile.TemporaryDirectory(dir=out) as temp:
    t = Path(temp)
    classes = t/'classes'
    classes.mkdir()
    run(jdk/'javac.exe','-encoding','UTF-8','-g','--release','8','-classpath',android,'-d',classes,*Path('features').rglob('*.java'))
    run(jdk/'jar.exe','cf',t/'features.jar','-C',classes,'.')
    run(bt/'d8.bat','--min-api','24','--lib',android,'--output',t,t/'features.jar')
    apk = t/'unsigned.apk'
    # Apktool's incremental cache ignores version changes in apktool.yml.
    manifest = Path('decoded/AndroidManifest.xml')
    if Path('decoded/apktool.yml').stat().st_mtime > manifest.stat().st_mtime:
        manifest.touch()
    run(jdk/'java.exe','-Xmx1500m','-jar',tool,'b','-j','3','-p','framework','-o',apk,'decoded')
    with ZipFile(apk,'a') as z:
        assert 'classes14.dex' not in z.namelist()
        z.write(t/'classes.dex','classes14.dex')
    run(bt/'zipalign.exe','-f','4',apk,t/'aligned.apk')
    signed = t/'Human-Activity-VS2.apk'
    run(bt/'apksigner.bat','sign','--ks',key,'--ks-key-alias','androiddebugkey','--ks-pass','pass:android','--key-pass','pass:android','--out',signed,t/'aligned.apk')
    run(bt/'apksigner.bat','verify','--verbose','--print-certs',signed)
    run(bt/'zipalign.exe','-c','4',signed)
    shutil.copyfile(signed,out/signed.name)
    print(out/signed.name)
