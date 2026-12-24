#!/usr/bin/env python3
"""Portable structural checks; this does not replace Swift compilation or device testing."""
from pathlib import Path
import json, plistlib, re, xml.etree.ElementTree as ET, hashlib
root = Path(__file__).resolve().parents[1]
project=(root/'ActivityHuman.xcodeproj/project.pbxproj').read_text()
objects=re.findall(r'^\s*([A-F0-9]{24}) = \{',project,re.M)
assert len(objects)==len(set(objects)), 'Duplicate Xcode object IDs'
references=set(re.findall(r'\b[A-F0-9]{24}\b',project))
assert references<=set(objects), 'Dangling Xcode object reference'
assert 'TARGETED_DEVICE_FAMILY = "1,2"' in project
assert 'IPHONEOS_DEPLOYMENT_TARGET = "16.0"' in project
swift=list((root/'ActivityHuman').rglob('*.swift'))
for file in swift: assert str(file.relative_to(root/'ActivityHuman')) in project
assert project.count('isa = PBXBuildFile')==len(swift)+2
with (root/'ActivityHuman/Info.plist').open('rb') as file: info=plistlib.load(file)
assert info['NSBluetoothAlwaysUsageDescription']
assert len(info['UISupportedInterfaceOrientations~ipad'])==4
assert not info.get('UIRequiresFullScreen',False)
ET.parse(root/'ActivityHuman.xcodeproj/xcshareddata/xcschemes/ActivityHuman.xcscheme')
assets=root/'ActivityHuman/Resources/Assets.xcassets'
for file in assets.rglob('Contents.json'):
    data=json.loads(file.read_text())
    for image in data.get('images',[]):
        if 'filename' in image: assert (file.parent/image['filename']).is_file()
assert len(list(assets.glob('ic_action_*.imageset')))==13
assert (assets/'AppLogo.imageset/AppLogo.png').is_file()
service=(root/'ActivityHuman/Services/BLEController.swift').read_text()
for suffix in ['001','002','003']:
    assert '6E400'+suffix+'-B5A3-F393-E0A9-E50E24DCCA9E' in service
assert 'type: .withResponse' in service and 'maximumWriteValueLength' in service
model=(root/'ActivityHuman/Services/AppModel.swift').read_text()
for command in ['VIEW','STOP','START,','DATASET,','DATASET_LABEL,','LOAD','DOWNLOAD,','CLEAR','OTA_BEGIN','OTA_CANCEL']:
    assert '"'+command in model, command
assert 'CollectionReply.parse(message)' in model and 'DOWNLOAD_END' in model
assert 'DATASET:SAVED,dataset all.txt' not in model
# Balanced delimiters, skipping Swift comments and string contents. Not a semantic Swift parser.
def balanced(text):
    stack=[]; index=0
    while index<len(text):
        if text.startswith('//',index):
            end=text.find('\n',index); index=len(text) if end<0 else end+1; continue
        if text.startswith('/*',index):
            end=text.find('*/',index+2); assert end>=0; index=end+2; continue
        char=text[index]
        if char=='"':
            index+=1
            while index<len(text):
                if text[index]=='\\': index+=2; continue
                if text[index]=='"': index+=1; break
                index+=1
            continue
        if char in '({[': stack.append(char)
        elif char in ')}]':
            assert stack and stack.pop()=={')':'(',']':'[','}':'{'}[char], f'delimiter mismatch at {index}'
        index+=1
    assert not stack,stack
for file in swift+list((root/'Tests').glob('*.swift')): balanced(file.read_text())
print(f'PASS: {len(swift)} app sources referenced; universal iPhone/iPad target; BLE UUIDs and commands; Info.plist; shared Xcode scheme; 13 animation assets; balanced delimiters')
print('NOT RUN: Swift compilation, Swift unit tests, simulator UI or physical BLE/OTA validation (requires Apple tools).')

core=(root/'ActivityHuman/Core/Models.swift').read_text()
reader=(root/'ActivityHuman/Core/TXTReader.swift').read_text()
views=(root/'ActivityHuman/Views/MainViews.swift').read_text()
data_views=(root/'ActivityHuman/Views/DataHistoryViews.swift').read_text()
assert 'DATASET:SAVED,' in core and 'CollectionReply.parse(message)' in model
assert 'fields.count >= 8' in reader and 'charactersIn:";"' in reader
assert 'if draw, let id = id' in model and 'DOWNLOAD_PATH,' in model
assert '.onChange(of: model.downloadedURL) { _ in files = model.store.txtFiles }' in data_views
assert views.index('.id("collectionControls")') < views.index('SetupHeading(number: "01"')
assert 'model.selectAction(action.code)' in views and 'allowedContentTypes:[.gif]' in views
assert 'updateConfirmed' in core and 'now - fallStarted < 2000' in core
assert 'activity_training_metrics.json' in project
print('PASS: numbered merged replies, semicolon/eight-column parser, explicit chart/download choice, controls order, GIF import and Android stable/fall handling')
