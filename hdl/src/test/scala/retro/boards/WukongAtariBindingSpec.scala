package retro.boards

import java.nio.charset.StandardCharsets
import java.nio.file.{Files, Path, Paths}
import org.scalatest.funsuite.AnyFunSuite

/**
 * The Wukong top's constraints, generated through jop-spinalhdl's generic
 * layer (WukongAtariBinding, hw.binding), hold the same substance as the
 * hand-written wukong_atari.xdc they replaced: every port on the same pin
 * with the same I/O standard, the 50 MHz clock, and the configuration bank.
 * Comments and order may differ, and the generated file adds no bitstream
 * compression (neither file asks for it).
 *
 * The hand-written file is kept here, frozen, as this spec's oracle
 * (hdl/src/test/resources/wukong_atari.handwritten.xdc). The Vivado flow
 * reads the generated one since 2026-12-25: built from each, the two
 * implementations gave identical I/O placement, routed timing and
 * utilization reports.
 *
 * PROVED RED 2026-12-25: with the SDRAM request's DQM0 and DQM1 swapped,
 * "sdram_dqm[0]: hand-written J25, generated K23" and its twin.
 */
class WukongAtariBindingSpec extends AnyFunSuite {

  /** port -> (pin, standard), the clocks (port -> period), the bank settings. */
  case class Parsed(pins: Map[String, (String, Option[String])], clocks: Map[String, String], cfg: Map[String, String])

  // A Scala Regex matches the whole line, so the port is everything inside
  // `[get_ports ...]`, braces and a bus bit's `[i]` included; `name` strips the
  // braces. (A pattern that stopped at the first `]` lost every bus bit.)
  private val ports = """\[get_ports (.+)\]"""
  private val dict = ("""set_property -dict \{PACKAGE_PIN (\S+)\s+IOSTANDARD (\S+)\} """ + ports).r
  private val pin = ("""set_property PACKAGE_PIN (\S+) """ + ports).r
  private val stdRx = """set_property IOSTANDARD (\S+) \[get_ports -regexp \{([^}]+)\}\]""".r
  private val std = ("""set_property IOSTANDARD (\S+) """ + ports).r
  private val clock = ("""create_clock -period (\S+) -name \S+ """ + ports).r
  private def name(p: String) = p.trim.stripPrefix("{").stripSuffix("}").trim
  private val cfgRx = """set_property (CFGBVS|CONFIG_VOLTAGE) (\S+) \[current_design\]""".r

  def parse(text: String): Parsed = {
    var pins = Map.empty[String, String]; var stds = Map.empty[String, String]
    var regexStds = Seq.empty[(scala.util.matching.Regex, String)]
    var clocks = Map.empty[String, String]; var cfg = Map.empty[String, String]
    for (l <- text.split("\n").map(_.trim) if l.nonEmpty && !l.startsWith("#")) l match {
      case dict(p, s, port)  => pins += name(port) -> p; stds += name(port) -> s
      case pin(p, port)      => pins += name(port) -> p
      case stdRx(s, rx)      => regexStds :+= (rx.r -> s)
      case std(s, port)      => stds += name(port) -> s
      case clock(period, port) => clocks += name(port) -> period
      case cfgRx(k, v)       => cfg += k -> v
      case _ =>
    }
    val withRx = pins.keys.map(p => p -> stds.get(p).orElse(regexStds.collectFirst { case (rx, s) if rx.matches(p) => s }))
    Parsed(pins.map { case (p, b) => p -> (b, withRx.toMap.apply(p)) }, clocks, cfg)
  }

  /** The repository root: the tests may run from it or from hdl/. */
  private def repo: Path =
    Seq(Paths.get("."), Paths.get("..")).find(p => Files.isDirectory(p.resolve("hdl/src/test/resources")))
      .getOrElse(fail("hdl/src/test/resources not found from " + Paths.get(".").toAbsolutePath))

  private lazy val handWritten = parse(new String(
    Files.readAllBytes(repo.resolve("hdl/src/test/resources/wukong_atari.handwritten.xdc")), StandardCharsets.UTF_8))
  private lazy val generated = parse(WukongAtariBinding.xdc)

  test("every port of the hand-written XDC, and no other, on the same pin with the same standard") {
    assert(handWritten.pins.size == 53, s"the hand-written file has ${handWritten.pins.size} pins")
    val ports = (handWritten.pins.keySet ++ generated.pins.keySet).toSeq.sorted
    val differ = ports.filter(p => handWritten.pins.get(p) != generated.pins.get(p))
      .map(p => s"$p: hand-written ${handWritten.pins.get(p)}, generated ${generated.pins.get(p)}")
    assert(differ.isEmpty, differ.mkString("\n  ", "\n  ", ""))
  }

  test("the 50 MHz clock and the configuration bank, as the hand-written file has them") {
    assert(generated.clocks == handWritten.clocks && handWritten.clocks == Map("clk_in" -> "20.000"))
    assert(generated.cfg == handWritten.cfg && handWritten.cfg == Map("CFGBVS" -> "VCCO", "CONFIG_VOLTAGE" -> "3.3"))
  }
}
