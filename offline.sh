#!/bin/bash
set -eu
export JAVA_HOME=${JAVA_HOME:-/home/mh/android-studio/jbr}
export PATH=$JAVA_HOME/bin:$ANDROID_HOME/build-tools/36.0.0:$PATH
a=$ANDROID_HOME/platforms/android-37.0/android.jar
c=$HOME/.gradle/caches
b=$PWD/build/manual
m=app/src/main
mkdir -p $b/{dex,gen,java}
libs=(); packs=(); res=()
for f in $c/9.6.0/transforms/*/transformed/*/jars/classes.jar; do
 d=${f%/jars/*}; n=${d##*/}
 case $n in *-1.8.0|core-1.10*|core-ktx-1.10*|core-1.5*|*-2.8.7|espresso*|monitor*|runner*|storage*|junit*|ui-test*|ui-tooling*|tracing-1.0*|annotation-1.0*) continue;; esac
 if [[ $n == lifecycle* ]] && unzip -p "$f" 'META-INF/*.version' 2>/dev/null |grep -q 2.8.7; then continue; fi
 libs+=("$f")
 for nested in "$d"/jars/libs/*.jar; do if [[ -f $nested ]]; then libs+=("$nested"); fi; done
 packs+=($(grep -o 'package="[^"]*"' $d/AndroidManifest.xml|cut -d'"' -f2))
 if [[ -d $d/res ]]; then
  [[ -f $b/$n.zip ]] || aapt2 compile --dir $d/res -o $b/$n.zip
  res+=(-R $b/$n.zip)
 fi
done
j=$c/modules-2/files-2.1
for n in annotation-jvm-1.9.1 core-common-2.2.0 collection-jvm-1.5.0 concurrent-futures-1.1.0 lifecycle-common-jvm-2.9.4 kotlinx-serialization-core-jvm-1.7.3 kotlinx-coroutines-android-1.9.0 kotlinx-coroutines-core-jvm-1.9.0 kotlin-stdlib-2.2.10 listenablefuture-1.0 annotations-13.0; do libs+=($(find $j -name "$n.jar")); done
joinpaths(){ local IFS=:; echo "$*"; }
cp=$(joinpaths "${libs[@]}")
compiler=$(find $j -name kotlin-compiler-embeddable-2.2.10.jar)
plugin=$(find $j -name kotlin-compose-compiler-plugin-embeddable-2.2.10.jar)
if [[ $1 == libs ]]; then
 d8 --min-api 26 --lib $a --output $b/dex "${libs[@]}"
 mkdir -p $b/spi
 for f in "${libs[@]}"; do unzip -oq "$f" 'META-INF/services/*' -d $b/spi 2>/dev/null || true; done
 exit
fi
kc(){ java -Xmx3g -cp "$compiler:$cp" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -jvm-target 11 -Xplugin=$plugin "$@"; }
if [[ $1 == instrumentation ]]; then
 t=$cp:$a:$b/app.jar:$(find $j -name junit-4.13.2.jar):$(find $j -name hamcrest-core-1.3.jar):$(find $c/9.6.0/transforms -path "*/transformed/*/jars/classes.jar" | grep -E "/(core-1.5.0|monitor-1.6.1|junit-1.1.5|runner-1.5.2)/" | paste -sd:)
 kc -classpath "$t" -d $b/instrumentation.jar app/src/androidTest
 exit
fi
if [[ $1 == test ]]; then
 t=$cp:$(find $j -name junit-4.13.2.jar):$(find $j -name hamcrest-core-1.3.jar)
 kc -classpath "$t:$b/app.jar:$a" -d $b/test.jar app/src/test
 java -cp "$t:$b/app.jar:$b/test.jar" org.junit.runner.JUnitCore com.mediaassistant.app.CoreTest
 exit
fi
sed 's/<manifest /<manifest package="com.mediaassistant.app" android:versionCode="1" android:versionName="1.0" /;s/<application /<application android:debuggable="true" /; /<application /i\ <uses-sdk android:minSdkVersion="26" android:targetSdkVersion="37"/>
' $m/AndroidManifest.xml > $b/AndroidManifest.xml
aapt2 compile --dir $m/res -o $b/custom.zip
aapt2 link -I $a --manifest $b/AndroidManifest.xml --java $b/gen --extra-packages "$(joinpaths "${packs[@]}")" --auto-add-overlay "${res[@]}" -R $b/custom.zip -A $m/assets -o $b/base.apk
javac --release 11 -d $b/java $(find $b/gen -name '*.java')
jar cf $b/r.jar -C $b/java .
kc -classpath "$a:$cp:$b/r.jar" -d $b/app.jar $m/java
[[ $1 == apk ]] || exit 0
cd $b
mkdir -p code
d8 --min-api 26 --lib $a --output code r.jar app.jar
cp code/classes.dex dex/classes$(($(ls dex/classes*.dex|wc -l)+1)).dex
mkdir -p lib; cp -r $c/9.6.0/transforms/*/transformed/graphics-path-*/jni/* lib/; zip -qr base.apk lib
zip -qj base.apk dex/*.dex
rm dex/classes$(ls dex/classes*.dex|wc -l).dex
(cd spi; zip -qr ../base.apk META-INF)
zipalign -f 4 base.apk aligned.apk
if [[ ! -f debug.jks ]]; then keytool -genkeypair -keystore debug.jks -storepass android -alias androiddebugkey -keyalg RSA -validity 10000 -dname CN=AndroidDebug; fi
apksigner sign --ks debug.jks --ks-pass pass:android --out MediaAssistant-debug.apk aligned.apk
apksigner verify --verbose MediaAssistant-debug.apk
