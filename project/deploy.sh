#! /bin/sh

# curl -4 -D - -X POST -u "$SONATYPE_USERNAME:$SONATYPE_PASSWORD" "https://ossrh-staging-api.central.sonatype.com/manual/upload/defaultRepository/org.eu.acolyte"

REPO="https://ossrh-staging-api.central.sonatype.com/service/local/staging/deploy/maven2/"

VERSION="$1"
KEY="$2"

if [ $# -lt 2 ]; then
  echo "Usage: $0 version gpg-key"
  exit 1
fi

echo "Password: "
read -s PASS

function deploy {
  BASE="$1"
  POM="$BASE.pom"

  if [ ! -r "$POM" ]; then
    echo "POM not found: $POM" > /dev/stderr

    while [ "x$R" != "xy" -a "x$R" != "xn" ]; do
      echo "Continue anyway [y/n] "
      read R
    done

    if [ "x$R" = "xn" ]; then
      exit 2
    fi
  else
    ARG=""

    if [ -r "$BASE-javadoc.jar" ]; then
      ARG="$ARG -Djavadoc=$BASE-javadoc.jar"
    fi

    if [ -r "$BASE-sources.jar" ]; then
      ARG="$ARG -Dsources=$BASE-sources.jar"
    fi

    expect << EOF
set timeout 300
log_user 0
spawn mvn gpg:sign-and-deploy-file -DuniqueVersion=false -Dpassphrase=$PASS -Dkeyname=$KEY -DpomFile=$POM -Dfile=$BASE.jar $ARG -Durl=$REPO -DrepositoryId=sonatype-nexus-staging
log_user 1
expect "BUILD SUCCESS"
expect eof
EOF
  fi
}

if [ "_$JAVA_MODULES" = "_" ]; then
  JAVA_MODULES="jdbc-driver datastore-driver"
fi

EXTRA_JAVA_MODULES="jdbc-dsl datastore-dsl"

if [ "_$SCALA_MODULES" = "_" ]; then
  SCALA_MODULES="jdbc-scala reactive-mongo-core-akka reactive-mongo-core-pekko reactive-mongo-akka reactive-mongo-pekko play-jdbc play-reactive-mongo"
fi

# SBT 2 layout: target/out/jvm/<scala-version | u>/<module>/
OUT="target/out/jvm"

# Full Scala versions (as in `crossScalaVersions`)
if [ "_$SCALA_VERSIONS" = "_" ]; then
  SCALA_VERSIONS="2.12.20 2.13.18 3.3.9"
fi

BASES=""

# Java-only modules (no Scala suffix)
for M in $JAVA_MODULES; do
  BASES="$BASES $OUT/u/$M/$M-$VERSION"
done

for M in $EXTRA_JAVA_MODULES; do
  B="$OUT/u/$M/$M-$VERSION"

  if [ -r "$B.jar" ]; then
    BASES="$BASES $B"
  fi
done

for V in $SCALA_VERSIONS; do
  MV=`echo "$V" | sed -e 's/^3.*/3/' -e 's/^\([0-9]*\.[0-9]*\).*/\1/'`

  for M in $SCALA_MODULES; do
    BASES="$BASES $OUT/scala-$V/$M/$M"_$MV-$VERSION
  done
done

for B in $BASES; do
  deploy "$B"
done
