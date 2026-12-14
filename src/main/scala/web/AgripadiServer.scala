package web

import logic.AgriLogic.*
import model.*
import ujson.*

import java.time.LocalDate
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference

object AgripadiServer extends cask.MainRoutes:

  private val initialState = AppState(
    periodeAktifId = "P1",
    daftarPeriode = List(PeriodeTanam("P1", "Musim Tanam 2026", 10, 2026)),
    daftarLahan = List(
      Lahan("L1", "Sawah Blok Utara", 1.5, "Sumbersari", "Blok dekat saluran utama"),
      Lahan("L2", "Sawah Blok Selatan", 2.0, "Patrang", "Blok area selatan")
    ),
    daftarBiaya = List.empty,
    daftarPanen = List.empty,
    daftarPenjualan = List.empty,
    targetPanenKg = 50000.0,
    persenDistribusi = 50.0
  )

  private val stateRef = new AtomicReference(initialState)
  private val stateLock = new Object

  private def currentState: AppState = stateRef.get()

  private def mutateState(update: AppState => Either[String, AppState]): Either[String, AppState] =
    stateLock.synchronized:
      update(stateRef.get()) match
        case Right(next) =>
          stateRef.set(next)
          Right(next)
        case Left(error) => Left(error)

  private def jsonResponse(value: ujson.Value, statusCode: Int = 200): cask.Response[String] =
    cask.Response(
      ujson.write(value),
      statusCode,
      Seq("Content-Type" -> "application/json; charset=utf-8")
    )

  private def success(data: ujson.Value): cask.Response[String] =
    jsonResponse(ujson.Obj("ok" -> true, "data" -> data))

  private def error(message: String, statusCode: Int = 400): cask.Response[String] =
    jsonResponse(ujson.Obj("ok" -> false, "error" -> message), statusCode)

  private def parseObject(request: cask.Request): Either[String, ujson.Obj] =
    try
      ujson.read(request.text()) match
        case obj: ujson.Obj => Right(obj)
        case _ => Left("Body harus berupa objek JSON.")
    catch
      case exception: ujson.ParseException =>
        Left(s"JSON tidak valid: ${exception.getMessage}")

  private def requiredString(obj: ujson.Obj, key: String): Either[String, String] =
    obj.value.get(key) match
      case Some(ujson.Str(value)) if value.trim.nonEmpty => Right(value.trim)
      case Some(_) => Left(s"Field '$key' harus berupa teks.")
      case None => Left(s"Field '$key' wajib diisi.")

  private def optionalString(obj: ujson.Obj, key: String): Either[String, String] =
    obj.value.get(key) match
      case None | Some(ujson.Null) => Right("")
      case Some(ujson.Str(value)) => Right(value.trim)
      case Some(_) => Left(s"Field '$key' harus berupa teks.")

  private def requiredDouble(obj: ujson.Obj, key: String): Either[String, Double] =
    obj.value.get(key) match
      case Some(ujson.Num(value)) => Right(value)
      case Some(_) => Left(s"Field '$key' harus berupa angka.")
      case None => Left(s"Field '$key' wajib diisi.")

  private def optionalDouble(obj: ujson.Obj, key: String): Either[String, Option[Double]] =
    obj.value.get(key) match
      case None | Some(ujson.Null) => Right(None)
      case Some(ujson.Num(value)) => Right(Some(value))
      case Some(_) => Left(s"Field '$key' harus berupa angka.")

  private def requiredInt(obj: ujson.Obj, key: String): Either[String, Int] =
    obj.value.get(key) match
      case Some(ujson.Num(value)) if value.isWhole => Right(value.toInt)
      case Some(_) => Left(s"Field '$key' harus berupa bilangan bulat.")
      case None => Left(s"Field '$key' wajib diisi.")

  private def nextId(prefix: String): String =
    s"$prefix-${UUID.randomUUID().toString.take(8)}"

  private def lahanFromJson(obj: ujson.Obj, id: String): Either[String, Lahan] =
    for
      nama <- requiredString(obj, "nama")
      luas <- requiredDouble(obj, "luasHa")
      lokasi <- optionalString(obj, "lokasi")
      keterangan <- optionalString(obj, "keterangan")
    yield Lahan(id, nama, luas, lokasi, keterangan)

  private def dashboardJson(state: AppState): ujson.Obj =
    val totalPanen = totalPanenPeriode(state)
    val totalBiaya = totalBiayaPeriode(state)
    val totalPendapatan = totalPendapatanPeriode(state)
    val laba = labaBersihPeriode(state)
    val (distribusi, stok) = hitungDistribusi(totalPanen, state.persenDistribusi)
    val totalPupuk = state.daftarLahan.map(l => rencanaPupuk(l.luasHa)).sum
    val totalBenih = state.daftarLahan.map(l => rencanaBenih(l.luasHa)).sum
    val musim = musimMenujuTarget(totalPanen, state.targetPanenKg, totalPanen)
    val targetTercapai = totalPanen >= state.targetPanenKg

    val lahanJson = state.daftarLahan.map { lahan =>
      val hasilKg = state.daftarPanen
        .filter(p => p.periodeId == state.periodeAktifId && p.lahanId == lahan.id)
        .map(_.jumlahKg)
        .sum
      val produktivitas = hitungProduktivitas(hasilKg, lahan.luasHa)
      val kategori = kategoriProduktivitas(produktivitas / 1000.0)
      ujson.Obj(
        "id" -> lahan.id,
        "nama" -> lahan.nama,
        "luasHa" -> lahan.luasHa,
        "lokasi" -> lahan.lokasi,
        "keterangan" -> lahan.keterangan,
        "hasilKg" -> hasilKg,
        "produktivitasKgHa" -> produktivitas,
        "kategori" -> kategori.toString,
        "labaBersih" -> labaBersihPerLahan(state, lahan.id),
        "pupukKg" -> rencanaPupuk(lahan.luasHa),
        "benihKg" -> rencanaBenih(lahan.luasHa)
      )
    }

    ujson.Obj(
      "periode" -> state.daftarPeriode.find(_.id == state.periodeAktifId).map(_.namaPeriode).getOrElse(state.periodeAktifId),
      "targetPanenKg" -> state.targetPanenKg,
      "persenDistribusi" -> state.persenDistribusi,
      "ringkasan" -> ujson.Obj(
        "totalPanenKg" -> totalPanen,
        "totalLuasHa" -> state.daftarLahan.map(_.luasHa).sum,
        "totalBiaya" -> totalBiaya,
        "totalPendapatan" -> totalPendapatan,
        "labaBersih" -> laba,
        "distribusiKg" -> distribusi,
        "stokKg" -> stok,
        "pupukKg" -> totalPupuk,
        "benihKg" -> totalBenih,
        "jenisGudang" -> tentukanPenyimpanan(stok).toString,
        "targetTercapai" -> targetTercapai,
        "musimMenujuTarget" -> musim
      ),
      "lahan" -> ujson.Arr(lahanJson*)
    )

  @cask.get("/")
  def index() =
    cask.StaticResource(
      "templates/dashboard.html",
      getClass.getClassLoader,
      Seq("Content-Type" -> "text/html; charset=utf-8")
    )

  @cask.get("/static/:file")
  def staticFile(file: String) =
    val contentType = file.toLowerCase match
      case name if name.endsWith(".css") => "text/css; charset=utf-8"
      case name if name.endsWith(".js") => "application/javascript; charset=utf-8"
      case name if name.endsWith(".svg") => "image/svg+xml"
      case _ => "application/octet-stream"
    cask.StaticResource(
      s"static/$file",
      getClass.getClassLoader,
      Seq("Content-Type" -> contentType)
    )

  @cask.get("/api/dashboard")
  def dashboard(): cask.Response[String] =
    success(dashboardJson(currentState))

  @cask.post("/api/lahan")
  def createLahan(request: cask.Request): cask.Response[String] =
    parseObject(request).flatMap(lahanFromJson(_, nextId("L"))).flatMap { lahan =>
      mutateState(tambahLahan(_, lahan))
    } match
      case Right(state) => success(dashboardJson(state))
      case Left(message) => error(message)

  @cask.put("/api/lahan/:id")
  def updateLahan(id: String, request: cask.Request): cask.Response[String] =
    parseObject(request).flatMap(lahanFromJson(_, id)).flatMap { lahan =>
      mutateState(ubahLahan(_, lahan))
    } match
      case Right(state) => success(dashboardJson(state))
      case Left(message) => error(message)

  @cask.delete("/api/lahan/:id")
  def deleteLahan(id: String): cask.Response[String] =
    mutateState(hapusLahan(_, id)) match
      case Right(state) => success(dashboardJson(state))
      case Left(message) => error(message)

  @cask.post("/api/parameter")
  def updateParameter(request: cask.Request): cask.Response[String] =
    parseObject(request).flatMap { obj =>
      for
        target <- requiredDouble(obj, "targetPanenKg")
        distribusi <- requiredDouble(obj, "persenDistribusi")
      yield (target, distribusi)
    }.flatMap { case (target, distribusi) =>
      if target <= 0 then Left("Target panen harus lebih dari 0 kg.")
      else if distribusi < 0 || distribusi > 100 then Left("Persentase distribusi harus antara 0 dan 100.")
      else mutateState(state => Right(state.copy(targetPanenKg = target, persenDistribusi = distribusi)))
    } match
      case Right(state) => success(dashboardJson(state))
      case Left(message) => error(message)

  @cask.post("/api/panen")
  def createPanen(request: cask.Request): cask.Response[String] =
    parseObject(request).flatMap { obj =>
      for
        lahanId <- requiredString(obj, "lahanId")
        jumlahKg <- requiredDouble(obj, "jumlahKg")
      yield Panen(nextId("PN"), currentState.periodeAktifId, lahanId, LocalDate.now(), jumlahKg)
    }.flatMap(panen => mutateState(catatPanen(_, panen))) match
      case Right(state) => success(dashboardJson(state))
      case Left(message) => error(message)

  @cask.post("/api/penjualan")
  def createPenjualan(request: cask.Request): cask.Response[String] =
    parseObject(request).flatMap { obj =>
      for
        panenId <- requiredString(obj, "panenId")
        jumlahKg <- requiredDouble(obj, "jumlahKg")
        hargaPerKg <- requiredDouble(obj, "hargaPerKg")
      yield Penjualan(nextId("JL"), panenId, LocalDate.now(), jumlahKg, hargaPerKg)
    }.flatMap(jual => mutateState(catatPenjualan(_, jual))) match
      case Right(state) => success(dashboardJson(state))
      case Left(message) => error(message)

  @cask.post("/api/biaya")
  def createBiaya(request: cask.Request): cask.Response[String] =
    parseObject(request).flatMap { obj =>
      for
        kategori <- requiredString(obj, "kategori")
        keterangan <- optionalString(obj, "keterangan")
        lahanId <- optionalString(obj, "lahanId")
        detail <- kategori match
          case "pupuk" =>
            for
              kuantitas <- requiredDouble(obj, "jumlah")
              harga <- requiredDouble(obj, "harga")
            yield KategoriBiaya.Pupuk(kuantitas, harga)
          case "tenagaKerja" =>
            for
              hari <- requiredInt(obj, "hari")
              upah <- requiredDouble(obj, "upah")
            yield KategoriBiaya.TenagaKerja(hari, upah)
          case "perawatan" =>
            requiredDouble(obj, "nominal").map(KategoriBiaya.Perawatan.apply)
          case _ => Left("Kategori biaya tidak valid.")
      yield Biaya(
        nextId("B"),
        currentState.periodeAktifId,
        Option(lahanId).filter(_.nonEmpty),
        LocalDate.now(),
        keterangan,
        detail
      )
    }.flatMap(biaya => mutateState(catatBiaya(_, biaya))) match
      case Right(state) => success(dashboardJson(state))
      case Left(message) => error(message)

  initialize()

@main def run(): Unit =
  AgripadiServer.main(Array.empty)
  Thread.sleep(Long.MaxValue)
