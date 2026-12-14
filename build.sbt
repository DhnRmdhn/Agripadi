val scala3Version = "3.9.0"

lazy val root = project
  .in(file("."))
  .settings(
    name := "agripadi",
    version := "0.1.0-SNAPSHOT",

    scalaVersion := scala3Version,

    Compile / run / mainClass := Some("web.run"),

    libraryDependencies ++= Seq(
      "com.lihaoyi" %% "cask" % "0.9.7",
      "org.xerial" % "sqlite-jdbc" % "3.45.3.0",
      "org.scalameta" %% "munit" % "1.3.6" % Test
    )
  )