ThisBuild / scalaVersion           := "2.13.18"
ThisBuild / crossScalaVersions     := Seq("2.13.18", "3.3.8")
ThisBuild / organization           := "com.permutive"
ThisBuild / versionPolicyIntention := Compatibility.BinaryAndSourceCompatible

addCommandAlias("ci-test", "fix --check; versionPolicyCheck; mdoc; publishLocal; +test")
addCommandAlias("ci-docs", "github; mdoc; headerCreateAll")
addCommandAlias("ci-publish", "versionCheck; github; ci-release")

lazy val documentation = project
  .enablePlugins(MdocPlugin)
  .dependsOn(`fs2-pubsub-pureconfig`)
  .settings(mdocAutoDependency := false)
  .settings(libraryDependencies ++= Dependencies.documentation)

lazy val `fs2-pubsub` = crossModule("fs2-pubsub")
  .enablePlugins(Http4sGrpcPlugin)
  .settings(libraryDependencies ++= Dependencies.`fs2-pubsub`.value)
  .settings(libraryDependencies ++= scalaVersion.value.on(2, 13)(Dependencies.grpc.value).getOrElse(Nil))
  .settings(libraryDependencies ++= scalaVersion.value.on(3)(Dependencies.grpc.value).getOrElse(Nil))
  .settings(libraryDependencies ~= {
    _.map(m => if (m.name == "http4s-grpc") m.excludeAll("com.thesamet.scalapb") else m)
  })
  .settings(Compile / PB.protoSources += baseDirectory.value.getParentFile / "src" / "main" / "protobuf")
  .settings(PB.generate / excludeFilter := "package.proto" || "http_request.proto" || "log_severity.proto")
  .settings(PB.generate / excludeFilter ~= (_ || new SimpleFileFilter(_.getPath.endsWith("/google/rpc/http.proto"))))
  .settings(scalacOptions += "-Wconf:src=src_managed/.*:s")
  .settings(Compile / PB.targets += scalapb.gen(grpc = false) -> (Compile / sourceManaged).value / "scalapb")
  .jvmSettings(libraryDependencies ++= Dependencies.`fs2-pubsub-jvm`)
  .jvmSettings(Test / fork := true)
  .jvmSettings(Test / run / fork := true)
  .nativeSettings(libraryDependencies += "io.github.cquiroz" %%% "scala-java-time" % "2.6.0")
  // Scala 3 only: Scala 2.13 + Scala Native miscompiles lambdas whose parameter is a value class (like `ProjectId`),
  // which the builder DSL relies on. Add 2.13 back once that is fixed upstream.
  .nativeSettings(scalaVersion := "3.3.8", crossScalaVersions := Seq("3.3.8"))

lazy val `fs2-pubsub-pureconfig` = module
  .dependsOn(`fs2-pubsub`.jvm)
  .settings(libraryDependencies ++= Dependencies.`fs2-pubsub-pureconfig`)

/** Like `module`, but cross-built for the JVM and Scala Native.
  *
  * Uses the `Pure` layout, so sources stay in `modules/<name>/src`. Platform-specific code goes in
  * `src/<config>/scala-jvm` or `src/<config>/scala-native`. The JVM project keeps the plain `<name>` id.
  */
def crossModule(name: String) =
  sbtcrossproject
    .CrossProject(name, file("modules") / name)(JVMPlatform, NativePlatform)
    .crossType(CrossType.Pure)
    .withoutSuffixFor(JVMPlatform)
    .settings(packageIsModule := true)
    .settings(Seq(Compile, Test).map { config =>
      config / unmanagedSourceDirectories +=
        baseDirectory.value.getParentFile / "src" / Defaults.nameForSrc(config.name) /
          s"scala-${crossProjectPlatform.value.identifier}"
    })
    // There is no previous Native release to compare against. Remove after the first release.
    .nativeSettings(versionPolicyPreviousVersions := Nil)
