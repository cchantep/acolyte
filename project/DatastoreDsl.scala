import sbt._
import Keys._

class DatastoreDsl(datastoreDriver: Project) {
  import Dependencies._

  lazy val project =
    Project(id = "datastore-dsl", base = file("datastore-dsl"))
      .settings(
        name := "datastore-dsl",
        Test / javacOptions ++= Seq("-Xlint:unchecked", "-Xlint:deprecation"),
        autoScalaLibrary := false,
        crossPaths := false,
        crossVersion := CrossVersion.disabled,
        libraryDependencies ++= {
          if (scalaBinaryVersion.value == "3") {
            Seq(
              "org.scala-lang" % "scala3-library_3" % scalaVersion.value % Test
            )
          } else Seq.empty[ModuleID]
        },
        libraryDependencies ++= Seq(
          "com.google.cloud" % "google-cloud-datastore" % "3.12.0" % Provided,
          "com.googlecode.objectify" % "objectify" % "6.1.4" % Test,
          "org.specs2" %% "specs2-core" % specsVer.value % Test
        )
      )
      .dependsOn(sbt.projectToLocalProject(datastoreDriver))

}
