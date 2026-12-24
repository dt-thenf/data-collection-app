"""Run from any directory with Python 3 and JDK 17+. No Android SDK required."""
from pathlib import Path
import subprocess
import tempfile

project = Path(__file__).resolve().parents[1]
java = project / 'app/src/main/java/com/ssalab/logger'
sources = [java / 'data' / (name + '.java') for name in
           ['RecognitionResult', 'ActivityStateFilter', 'RecognitionStream', 'ImuSample', 'ImuTimeline', 'RecognitionSessionLog']]
sources += [java / 'ui/overview/StableAxisScale.java', Path(__file__).with_name('RecognitionRegressionTest.java')]
sources += [Path(__file__).with_name('ImuTimelineTest.java'), Path(__file__).with_name('StableDecisionTest.java')]
sources += [java/'model/RecognizedAction.java', Path(__file__).with_name('RecognitionSessionLogTest.java')]
sources += [java/'data/FallAlertController.java', Path(__file__).with_name('LyingFallRegressionTest.java')]
with tempfile.TemporaryDirectory(prefix='activity_checks_') as classes:
    subprocess.run(['java', 'com.sun.tools.javac.Main', '-encoding', 'UTF-8', '-d', classes,
                    *map(str, sources)], check=True)
    subprocess.run(['java', '-cp', classes, 'com.ssalab.logger.data.RecognitionRegressionTest'], check=True)
    subprocess.run(['java', '-cp', classes, 'com.ssalab.logger.data.StableDecisionTest'], check=True)
    subprocess.run(['java', '-cp', classes, 'com.ssalab.logger.data.LyingFallRegressionTest'], check=True)
    subprocess.run(['java', '-cp', classes, 'com.ssalab.logger.data.ImuTimelineTest'], check=True)
    subprocess.run(['java', '-cp', classes, 'com.ssalab.logger.data.RecognitionSessionLogTest'], check=True)
