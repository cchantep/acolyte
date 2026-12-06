import sbt._
import Keys._

class JdbcDsl(jdbcDriver: Project) {
  import Dependencies._

  lazy val project =
    Project(id = "jdbc-dsl", base = file("jdbc-dsl"))
      .settings(
        name := "jdbc-dsl",
        // javacOptions in := Seq("-source", "1.8", "-target", "1.8"),
        Test / javacOptions ++= Seq("-Xlint:unchecked", "-Xlint:deprecation"),
        autoScalaLibrary := scalaBinaryVersion.value == "3",
        libraryDependencies +=
          ("org.specs2" %% "specs2-core" % specsVer.value % Test)
            .exclude("org.scala-lang" %% "scala3-library"),
        crossPaths := false,
        crossVersion := CrossVersion.disabled
      )
      .dependsOn(sbt.projectToLocalProject(jdbcDriver))

}
