package retro.boards

import hw.{Board, BoardDevice, IoStandard, SystemAssembly}
import hw.binding.{PinBinding, PinKind, PortDir, PortRequest, Request, Resource, Xdc, XdcLine, XdcSection}

// ============================================================================
// The Atari 800's Wukong board binding, on jop-spinalhdl's generic layer
// (hw.binding; its status item 216, step 5).
//
// The board's facts -- which ball each signal is on -- are the hardware
// project's (boards/qmtech-wukong-xc7a100t.toml): the 50 MHz clock, the reset key, the
// HDMI pairs, the J11 header and the W9825 SDRAM. What is plugged into J11
// is this rig's: the Pico 2 W's SPI1 link (picoSpiRig). The port names are
// this design's (the requests below). Atari800WukongTop makes its ports from
// these requests, and `xdc` binds the same requests into its constraints, so
// a port and its pin cannot be named apart.
// ============================================================================
object WukongAtariBinding {

  /** The Pico 2 W's SPI1 link on the Wukong's J11 header: the supervisor's
    * channel to the FPGA. A rig, not the board: what is plugged into J11 is a
    * property of the setup (J11 pins 1-4 are H4, F4, A4, A5). */
  val picoSpiRig = Board(
    name = "pico2w-spi1-on-j11",
    devices = Seq(BoardDevice("PICO_SPI1", mapping = Map(
      "SCK" -> "J11:3", "MOSI" -> "J11:4", "CSn" -> "J11:2", "MISO" -> "J11:1"))))

  val assembly = SystemAssembly("wukong-atari", Seq(Board.named("qmtech-wukong-xc7a100t"), picoSpiRig))

  private def in1(signal: String, port: String)  = PortRequest.bool(signal, port, PortDir.In)
  private def out1(signal: String, port: String) = PortRequest.bool(signal, port, PortDir.Out)
  private def bus(port: String, dir: PortDir, signals: Seq[String]) = PortRequest.bus(port, dir, signals)
  private def tmds(r: PortRequest) = r.copy(ioStandard = Some(IoStandard.Tmds33))

  // The design's requests, in the order its top declares the ports.
  val clock = in1("CLK50M", "clk_in")
  val reset = in1("reset", "rst_n")
  val spi = Seq(in1("SCK", "fpga_spi_sck"), in1("MOSI", "fpga_spi_mosi"),
    in1("CSn", "fpga_spi_csn"), out1("MISO", "fpga_spi_miso"))
  val hdmi = Seq(tmds(out1("CLK_P", "tmds_clk_p")), tmds(out1("CLK_N", "tmds_clk_n")),
    tmds(bus("tmds_data_p", PortDir.Out, Seq("D0_P", "D1_P", "D2_P"))),
    tmds(bus("tmds_data_n", PortDir.Out, Seq("D0_N", "D1_N", "D2_N"))))
  val sdram = Seq(out1("CLK", "sdram_clk"), out1("CKE", "sdram_cke"), out1("CS_n", "sdram_csn"),
    out1("RAS_n", "sdram_rasn"), out1("CAS_n", "sdram_casn"), out1("WE_n", "sdram_wen"),
    bus("sdram_ba", PortDir.Out, Seq("BA0", "BA1")),
    bus("sdram_addr", PortDir.Out, (0 to 12).map(i => s"A$i")),
    bus("sdram_dqm", PortDir.Out, Seq("DQM0", "DQM1")),
    bus("sdram_dq", PortDir.Analog, (0 to 15).map(i => s"DQ$i")))

  private val board = Board.named("qmtech-wukong-xc7a100t")
  private val clock50 = board.clocks.find(_.name == "CLK50M").get

  /** Every port's pin: the requests bound through the assembly. */
  def bindings: Seq[PinBinding] =
    Request.bind(assembly, Resource.clock(clock50), Seq(clock), PinKind.Clock) ++
      Request.bind(assembly, "SWITCH", Seq(reset), PinKind.Reset(activeLow = true)) ++
      Request.bind(assembly, "PICO_SPI1", spi, PinKind.Device) ++
      Request.bind(assembly, "HDMI", hdmi, PinKind.Device) ++
      Request.bind(assembly, "W9825G6JH6", sdram, PinKind.Sdram)

  /** The XDC: this design's layout, through the generic renderer. */
  def xdc: String = {
    val pins = bindings
    def of(rs: Seq[PortRequest]) = { val ports = rs.flatMap(_.bits.map(_._1)).toSet; pins.filter(b => ports(b.port)) }
    Xdc.render(
      header = Seq("QMTech Wukong (XC7A100T) -- the Atari 800 at 1080p.",
        "Generated from jop-spinalhdl's hw.binding (WukongAtariBinding) -- do not hand-edit."),
      sections = Seq(
        XdcSection(Seq("50 MHz oscillator + reset button"), of(Seq(clock, reset)),
          Seq(XdcLine.CreateClock("clk_in", BigDecimal("20.000"), "clk_in"))),
        XdcSection(Seq("HDMI TMDS (bank 35, TMDS_33)"), of(hdmi)),
        XdcSection(Seq("Supervisor SPI link (Pico 2 W SPI1 on J11)"), of(spi)),
        XdcSection(Seq("W9825 SDRAM"), of(sdram))),
      assembly, board.fpga.get, "Atari800WukongTop", compress = false)
  }
}

/** Writes the generated XDC: `generated/wukong_atari.xdc`, or the path given. */
object Atari800WukongXdc extends App {
  val path = args.headOption.getOrElse("generated/wukong_atari.xdc")
  val f = new java.io.File(path)
  Option(f.getParentFile).foreach(_.mkdirs())
  val w = new java.io.PrintWriter(f)
  try w.print(WukongAtariBinding.xdc) finally w.close()
  println(s"Wrote $path")
}
