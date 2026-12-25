// atari800-spinalhdl: retro FPGA cores (SpinalHDL) + RP2040/Pico supervisor.
//
// Usage (generate SystemVerilog for a board top):
//   sbt "hdl/runMain retro.boards.Atari800WukongSv"
//   sbt "hdl/runMain retro.boards.Atari800Rp2040HdmiLgSv"

// JOP's hardware project -- the boards, the parts and the generic pin binding
// (hw.binding) -- from the sibling checkout, as source (jop-spinalhdl's status
// item 216, step 5). The Wukong top makes its ports and its XDC from it.
lazy val hardware = ProjectRef(file("../jop-spinalhdl"), "hardware")

lazy val hdl = (project in file("hdl"))
  .dependsOn(hardware)
  .settings(
    name := "hdl",
    scalaVersion := "2.13.18",
    libraryDependencies ++= Seq(
      "com.github.spinalhdl" %% "spinalhdl-core" % "1.12.2",
      "com.github.spinalhdl" %% "spinalhdl-lib"  % "1.12.2",
      compilerPlugin("com.github.spinalhdl" %% "spinalhdl-idsl-plugin" % "1.12.2")
    ),
    libraryDependencies += "org.scalatest" %% "scalatest" % "3.2.19" % Test,
    fork := true,
    Test / fork := true,
    Test / parallelExecution := false,
    Test / envVars ++= Seq("FB_DEBUG", "FB_TRACE").flatMap(k => sys.env.get(k).map(k -> _)).toMap,
    Compile / run / baseDirectory := (ThisBuild / baseDirectory).value
  )
