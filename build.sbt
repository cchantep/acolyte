import scala.util.Properties.isJavaAtLeast

import Dependencies._

// Settings
ThisBuild / organization := "org.eu.acolyte"

// JDBC
val jdbcDriver = JdbcDriver.project

val jdbcDsl = new JdbcDsl(jdbcDriver).project

val jdbcScala = new JdbcScala(jdbcDriver).project

val playJdbc = new PlayJdbc(jdbcScala).project

val jdbcMcp = JdbcMcp.project.dependsOn(jdbcDriver)

// Datastore
val datastoreDriver = DatastoreDriver.project

val datastoreDsl = new DatastoreDsl(datastoreDriver).project

// ReactiveMongo
val rm = new ReactiveMongo()
val reactiveMongoCoreAkka = rm.akkaCoreProject
val reactiveMongoCorePekko = rm.pekkoCoreProject
val reactiveMongoAkka = rm.akkaProject
val reactiveMongoPekko = rm.pekkoProject
val playReactiveMongo = rm.playProject

lazy val studio = (sbt.project in file("studio")).settings(
  autoScalaLibrary := false,
  crossPaths := false,
  crossVersion := CrossVersion.disabled,
  resolvers += "Tatami Releases".at(
    "https://raw.github.com/cchantep/tatami/master/releases"
  ),
  libraryDependencies ++= Seq(
    "melasse" % "melasse-core" % "1.0",
    "de.sciss" % "syntaxpane" % "1.3.0",
    "org.apache.commons" % "commons-lang3" % "3.22.0"
  ),
  assembly / mainClass := Some("acolyte.Studio"),
  assembly / assemblyJarName := s"acolyte-studio-${version.value}.jar"
)

// Aggregation
lazy val root = Project(id = "acolyte", base = file("."))
  .settings(Publish.settings)
  .aggregate(
    reactiveMongoCoreAkka,
    reactiveMongoCorePekko,
    reactiveMongoAkka,
    reactiveMongoPekko,
    jdbcDriver,
    jdbcScala,
    studio,
    jdbcMcp
  )
  .disablePlugins(HighlightExtractorPlugin, ScaladocExtractorPlugin)
  .aggregate(playJdbc, jdbcDsl, datastoreDriver, datastoreDsl, playReactiveMongo)
