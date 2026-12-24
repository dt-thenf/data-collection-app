from pathlib import Path
import xml.etree.ElementTree as E,re,hashlib,json
project=Path(__file__).resolve().parents[1]
p=project/'app/src/main';r=p/'res';a='{http://schemas.android.com/apk/res/android}'
resources={t:set() for t in ['id','drawable','color','layout','string','dimen','style','menu']}
for f in r.rglob('*'):
 if not f.is_file():continue
 kind=f.parent.name.split('-')[0]
 if kind in resources:resources[kind].add(f.stem)
 if f.suffix=='.xml':
  root=E.parse(f).getroot()
  for el in root.iter():
   id=el.get(a+'id','')
   if id.startswith('@+id/'):resources['id'].add(id.split('/')[-1])
  if kind=='values':
   for el in root:
    typ=el.get('type',el.tag)
    if typ in resources:resources[typ].add(el.get('name'))
for f in (p/'java').rglob('*.java'):
 code=f.read_text()
 if re.search(r'(?<![\w.])R\.',code) and 'package com.ssalab.logger;' not in code:
  assert 'import com.ssalab.logger.R;' in code,(f.name,'Missing app R import')
 for typ,name in re.findall(r'(?<![\w.])R\.(\w+)\.(\w+)',f.read_text()):
  if typ in resources:assert name in resources[typ],(f.name,typ,name)
for layout,source in [('dialog_recognition_details','ui/history/RecognitionDetailsDialog.java'),('dialog_device_connected','ui/device/ConnectionDialogFragment.java'),('dialog_recognition','ui/overview/RecognitionDialogFragment.java'),('fragment_overview','ui/overview/OverviewFragment.java'),('fragment_device','ui/device/DeviceFragment.java'),('fragment_history','ui/history/HistoryFragment.java'),('fragment_report','ui/report/ReportFragment.java')]:
 t=E.parse(r/'layout'/f'{layout}.xml');ids=[x.get(a+'id','').split('/')[-1] for x in t.iter() if x.get(a+'id')]
 assert len(ids)==len(set(ids)),layout
 fields=set(re.findall(r'\bbinding\.([a-z]\w*)',(p/'java/com/ssalab/logger'/source).read_text()))-{'getRoot'}
 assert not fields-set(ids),(layout,fields-set(ids))
 print(layout,': ViewBinding names and unique IDs OK')
t=E.parse(r/'layout/fragment_overview.xml');body=t.getroot()[0]
assert len(body)>=4, 'Main dashboard must retain its primary sections'
assert any(el.get(a+'id')=='@+id/btnOverviewStart' for el in body.iter())
assert any(el.get(a+'id')=='@+id/liveImuChart' for el in body.iter())
both=next(el for el in E.parse(r/'menu/live_chart_modes.xml').iter() if el.get(a+'id')=='@+id/chipBoth')
assert both.get(a+'checked')=='true'
assert not any(el.get(a+'id')=='@+id/actionCatalogue' for el in t.iter())
assert E.parse(r/'layout/view_action_catalogue.xml')
print('Default dual mode, compact four-section hierarchy and direct chart placement verified')
baseline=json.loads(Path(__file__).with_name('original_assets_sha256.json').read_text())
for name,expected in baseline.items():
 assert hashlib.sha256((project/name).read_bytes()).hexdigest()==expected,name
print(str(len(baseline))+' original retained assets remain byte-identical')
# Both chart palettes retain readable signal contrast over their cards.
def luminance(hex):
 v=[int(hex[i:i+2],16)/255 for i in (1,3,5)];v=[x/12.92 if x<=.04045 else ((x+.055)/1.055)**2.4 for x in v];return .2126*v[0]+.7152*v[1]+.0722*v[2]
for mode in ['values','values-night']:
 c={el.get('name'):el.text for el in E.parse(r/mode/'colors.xml').getroot()}
 for name in ['chart_ax','chart_ay','chart_az','chart_gx','chart_gy','chart_gz']:
  low,high=sorted([luminance(c[name]),luminance(c['glass_surface'])]);ratio=(high+.05)/(low+.05);assert ratio>=3,(mode,name,ratio)
 print(mode,': all six IMU lines meet 3:1 graphical contrast')

ids={x.get(a+'id','').split('/')[-1] for x in E.parse(r/'layout/dialog_recognition.xml').iter() if x.get(a+'id')}
source=(p/'java/com/ssalab/logger/ui/overview/OverviewFragment.java').read_text()
fields=set(re.findall(r'\bpopup\.([a-z]\w*)',source))-{'getRoot'}
# Popup DialogFragment methods are not view fields.
fields-= {'refresh','dismissAllowingStateLoss'}
assert not fields-ids,fields-ids
print('Popup projection: all bound controls resolve to its layout')

# A bounded RecyclerView is the only vertical scroller in the recognition pane.
t=E.parse(r/'layout/fragment_report.xml');root=t.getroot();parents={child:parent for parent in root.iter() for child in parent}
listing=next(e for e in root.iter() if e.get(a+'id')=='@+id/recognitionList')
assert listing.get(a+'layout_height')=='match_parent'
node=listing;ancestors=[]
while node in parents:
 node=parents[node];ancestors.append(node)
assert not any('ScrollView' in e.tag for e in ancestors)
assert any(e.get(a+'layout_height')=='0dp' and e.get(a+'layout_weight')=='1' for e in ancestors)
assert root.get(a+'layout_height')=='match_parent'
summary=E.parse(r/'layout/view_recognition_summary.xml')
ids={e.get(a+'id','').split('/')[-1] for e in summary.iter() if e.get(a+'id')}
assert {'tvReportAction','tvEmptyRecognition','btnClearRecognitionReports'}<=ids
print('Recognition history: bounded list, scrollable summary, no competing vertical ScrollView')
root=E.parse(r/'layout/fragment_device.xml').getroot();order=[e.get(a+'id','') for e in root[0]]
assert order.index('@+id/deviceStatus')<order.index('@+id/appearanceCard')<order.index('@+id/bluetoothCard')
group=next(e for e in root.iter() if e.get(a+'id')=='@+id/themeOptions')
assert group.get(a+'orientation')=='horizontal' and len(group)==3
assert all(e.get(a+'minHeight')=='48dp' for e in group)
manifest=E.parse(p/'AndroidManifest.xml')
assert any(e.get(a+'name')=='android.permission.VIBRATE' for e in manifest.getroot().findall('uses-permission'))
print('Settings order, compact three-way appearance control, vibration permission verified')
metrics=json.loads((p/'assets/activity_training_metrics.json').read_text())
assert len(metrics['per_class_recall_percent'])==11
assert set(['Jumping','Climbing'])<=metrics['per_class_recall_percent'].keys()
for label in ['jumping','climbing']:
 alias=E.parse(r/'drawable'/('ic_action_'+label+'.xml')).getroot()
 assert alias.tag=='bitmap' and alias.get(a+'tint')=='@color/activity_'+('orange' if label=='jumping' else 'blue')
 assert (r/'drawable-nodpi'/('action_'+label+'_mask.png')).is_file()
print('11 activity metrics slots and two palette-matched silhouette assets verified')

# Author lives at the bottom of Settings and global dialogs are excluded from tab navigation.
device=E.parse(r/'layout/fragment_device.xml').getroot()
assert device[0][-1].get(a+'id')=='@+id/authorFooter'
assert any(e.get(a+'text')=='design by PD' for e in device[0][-1].iter())
mode_source=(p/'java/com/ssalab/logger/ui/device/DeviceFragment.java').read_text()
assert 'binding.authorFooter.setVisibility(collectionMode ? View.GONE : View.VISIBLE)' in mode_source
activity=(p/'java/com/ssalab/logger/MainActivity.java').read_text()
assert 'if (current instanceof DialogFragment) continue;' in activity
notice=activity.split('private void showConnectionNotice()',1)[1].split('@Override',1)[0]
assert 'selectedTab' not in notice
assert notice.index('.showNow(')<notice.index('acknowledgeConnectionNotice')<notice.index('DeviceFeedback.get(this).connected()')
assert 'getSupportFragmentManager(), ConnectionDialogFragment.TAG' in notice
popup=E.parse(r/'layout/dialog_device_connected.xml').getroot()
assert popup.tag=='ScrollView'
assert popup.get(a+'background')=='@drawable/bg_dialog_surface'
print('Author footer, all-tab popup host, acknowledge-after-show, theme-aware scrollable dialog verified')

# One bounded RecyclerView owns all catalogue scrolling, including large-text layouts.
catalogue=E.parse(r/'layout/view_action_catalogue.xml').getroot()
assert catalogue.tag=='LinearLayout' and catalogue.get(a+'layout_height')=='match_parent'
scroll=next(e for e in catalogue if e.tag=='androidx.recyclerview.widget.RecyclerView')
assert scroll.get(a+'layout_height')=='0dp' and scroll.get(a+'layout_weight')=='1'
assert scroll.get(a+'id')=='@+id/actionCatalogue' and scroll.get(a+'paddingBottom')=='20dp'
assert not any('ScrollView' in e.tag for e in catalogue.iter())
presentation=(p/'java/com/ssalab/logger/ui/ActivityPresentation.java').read_text()
entries=presentation.split('Arrays.asList(',1)[1].split('));',1)[0]
icons=re.findall(r'R.drawable.(ic_action_\w+)',entries)
assert len(icons)==len(set(icons))==11
assert icons[-2:]==['ic_action_jumping','ic_action_climbing']
assert any(e.get(a+'id')=='@+id/btnCloseCatalogue' for e in catalogue[0].iter())
sheet=(p/'java/com/ssalab/logger/ui/overview/ActionCatalogueDialogFragment.java').read_text()
assert 'extends DialogFragment' in sheet and 'onCreateDialog' in sheet and 'GridLayoutManager' in sheet
assert 'requireView()' not in sheet and 'removeAllViews' not in sheet and 'BottomSheet' not in sheet
assert 'setAdapter(null)' in sheet and 'CatalogueLayout.columns' in sheet
catalogue_ids={e.get(a+'id','').split('/')[-1] for e in catalogue.iter() if e.get(a+'id')}
root_fields=set(re.findall(r'(?<!holder\.)\bbinding\.([a-z]\w*)',sheet))-{'getRoot'}
assert not root_fields-catalogue_ids,(root_fields,catalogue_ids)
cell=E.parse(r/'layout/item_action_catalogue.xml').getroot()
cell_ids={e.get(a+'id','').split('/')[-1] for e in cell.iter() if e.get(a+'id')}
assert not set(re.findall(r'holder\.binding\.([a-z]\w*)',sheet))-cell_ids
print('Catalogue: 11 unique activities, bounded RecyclerView, adaptive columns and binding contracts')

# The two new silhouettes cannot inherit dark text colours; original state assets are untouched.
for name in ['recognition','transition']:
 glyph=E.parse(r/'drawable'/f'ic_action_{name}.xml').getroot()
 for path in glyph:
  assert path.get(a+'fillColor') in ['#FFFFFF','@android:color/transparent']
  assert path.get(a+'strokeColor','#FFFFFF')=='#FFFFFF'
 bg=E.parse(r/'drawable'/f'bg_activity_{name}.xml').getroot().find('solid').get(a+'color')
 assert 1.05/(luminance(bg)+.05)>=4.5
for file in ['ui/overview/OverviewFragment.java','ui/history/HistoryAdapter.java']:
 source=(p/'java/com/ssalab/logger'/file).read_text()
 assert 'ActivityPresentation.forLabel' in source and 'ic_action_unknown' not in source
for file,id in [('fragment_overview','btnQuickHelp'),('fragment_device','btnScreenHelp'),('fragment_history','btnHistoryHelp'),('fragment_report','btnReportHelp')]:
 root=E.parse(r/'layout'/f'{file}.xml').getroot()
 btn=next(e for e in root.iter() if e.get(a+'id')=='@+id/'+id)
 assert btn.get(a+'text')=='Trợ giúp' and btn.get(a+'minHeight')=='48dp'
device_ids={e.get(a+'id','').split('/')[-1] for e in device.iter() if e.get(a+'id')}
assert {'informationSection','aboutDeviceSection','aboutAppSection','tvAppVersion','tvAboutDeviceName','btnInfoGuide','btnInfoActions','btnDeviceInfo'}<=device_ids
for section in ['informationSection','aboutDeviceSection','aboutAppSection']:
 assert f'binding.{section}.setVisibility(collectionMode ? View.GONE : View.VISIBLE)' in mode_source
assert 'getPackageInfo(' in mode_source and 'PackageInfoCompat.getLongVersionCode' in mode_source
print('Theme-safe white silhouettes, readable contrast, shared activity mapping, labelled help and live app/device information')

for text,color in [('Thiết lập phiên thu','primary'),('Theo dõi phiên','purple_accent')]:
 heading=next(e for e in device.iter() if e.get(a+'text')==text)
 assert heading.get(a+'textColor')=='@color/'+color
 for mode in ['values','values-night']:
  c={e.get('name'):e.text for e in E.parse(r/mode/'colors.xml').getroot()}
  lo,hi=sorted([luminance(c[color]),luminance(c['glass_surface'])])
  assert (hi+.05)/(lo+.05)>=4.5,(text,mode)
popup=E.parse(r/'layout/dialog_session_saved.xml').getroot()
assert popup.tag=='ScrollView' and popup.get(a+'background')=='@drawable/bg_dialog_surface'
assert any(e.get(a+'text')=='Đã lưu phiên thành công' for e in popup.iter())
ids={e.get(a+'id','').split('/')[-1] for e in popup.iter() if e.get(a+'id')}
source=(p/'java/com/ssalab/logger/ui/overview/SessionSavedDialogFragment.java').read_text()
assert not (set(re.findall(r'\bbinding\.([a-z]\w*)',source))-{'getRoot'})-ids
assert 'Đã lưu phiên nhận diện' not in (p/'java/com/ssalab/logger/ui/overview/OverviewFragment.java').read_text()
notice=activity.split('private void showSessionNotice()',1)[1].split('private void requestConnectionNotice()',1)[0]
assert 'if (result.success)' in notice and notice.index('.showNow(')<notice.index('manager.acknowledge(')
assert 'getSupportFragmentManager(), SessionSavedDialogFragment.TAG' in notice
print('Unnumbered coloured collection titles meet 4.5:1 contrast; saved-session popup binding and global success delivery verified')
