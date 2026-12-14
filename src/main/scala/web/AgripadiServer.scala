package web

import logic.AgriLogic.*
import model.*
import repository.DatabaseStore
import ujson.*

import java.nio.charset.StandardCharsets
import java.net.URLEncoder
import java.net.URLDecoder
import java.time.LocalDate
import java.util.UUID
import java.util.concurrent.{ConcurrentHashMap, atomic}
import scala.jdk.CollectionConverters.*

object AgripadiServer extends cask.MainRoutes:

  DatabaseStore.initialize()

  private val stateRef = new atomic.AtomicReference(DatabaseStore.loadState())
  private val stateLock = new Object
  private val sessions = new ConcurrentHashMap[String, String]

  private def currentState: AppState = stateRef.get()

  private def mutateState(update: AppState => Either[String, AppState]): Either[String, AppState] =
    stateLock.synchronized:
      update(stateRef.get()) match
        case Right(next) =>
          try
            DatabaseStore.saveState(next)
            stateRef.set(next)
            Right(next)
          catch
            case error: java.sql.SQLException =>
              Left(s"Database gagal menyimpan data: ${error.getMessage}")
        case Left(error) => Left(error)

  private def jsonResponse(
    value: ujson.Value,
    statusCode: Int = 200,
    cookies: Seq[cask.Cookie] = Nil
  ): cask.Response[String] =
    cask.Response(
      ujson.write(value),
      statusCode,
      Seq("Content-Type" -> "application/json; charset=utf-8"),
      cookies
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
      case Some(ujson.Num(value)) if value.isWhole && value >= 1 => Right(value)
      case Some(_) => Left(s"Field '$key' harus berupa bilangan bulat minimal 1.")
      case None => Left(s"Field '$key' wajib diisi.")

  private def requiredInt(obj: ujson.Obj, key: String): Either[String, Int] =
    obj.value.get(key) match
      case Some(ujson.Num(value)) if value.isWhole && value >= 1 => Right(value.toInt)
      case Some(_) => Left(s"Field '$key' harus berupa bilangan bulat minimal 1.")
      case None => Left(s"Field '$key' wajib diisi.")

  private def nextId(prefix: String): String =
    s"$prefix-${UUID.randomUUID().toString.take(8)}"

  private def authenticated(request: cask.Request): Boolean =
    request.cookies.get("agripadi_session").exists(cookie => sessions.containsKey(cookie.value))

  private def guardedApi(request: cask.Request)(action: => cask.Response[String]): cask.Response[String] =
    if authenticated(request) then action
    else error("Silakan login untuk menggunakan fitur ini.", 401)

  private def readResource(path: String): String =
    val stream = getClass.getClassLoader.getResourceAsStream(path)
    if stream == null then throw new IllegalStateException(s"Resource tidak ditemukan: $path")
    val bytes = stream.readAllBytes()
    stream.close()
    new String(bytes, StandardCharsets.UTF_8)

  private def pageResponse(request: cask.Request, path: String): cask.Response[String] =
    if authenticated(request) then
      cask.Response(
        readResource(path),
        200,
        Seq(
          "Content-Type" -> "text/html; charset=utf-8",
          "Cache-Control" -> "no-store"
        )
      )
    else
      val next = URLEncoder.encode(s"/${path.stripPrefix("templates/").stripSuffix(".html")}", StandardCharsets.UTF_8)
      cask.Response(
        "",
        302,
        Seq(
          "Location" -> s"/login?next=$next",
          "Cache-Control" -> "no-store"
        )
      )

  private def redirect(path: String): cask.Response[String] =
    cask.Response(
      "",
      302,
      Seq(
        "Location" -> path,
        "Cache-Control" -> "no-store"
      )
    )

  private def redirectWithCookie(path: String, cookie: cask.Cookie): cask.Response[String] =
    cask.Response(
      "",
      302,
      Seq(
        "Location" -> path,
        "Cache-Control" -> "no-store"
      ),
      Seq(cookie)
    )

  private def formLogin(request: cask.Request): Option[(String, String)] =
    val contentType = request.headers.get("content-type").flatMap(_.headOption).getOrElse("")
    if !contentType.startsWith("application/x-www-form-urlencoded") then None
    else
      val values = request.text().split("&").flatMap { entry =>
        entry.split("=", 2) match
          case Array(key, value) =>
            Some(URLDecoder.decode(key, StandardCharsets.UTF_8) -> URLDecoder.decode(value, StandardCharsets.UTF_8))
          case _ => None
      }.toMap
      for
        username <- values.get("username")
        password <- values.get("password")
      yield (username, password)

  private def lahanFromJson(obj: ujson.Obj, id: String): Either[String, Lahan] =
    for
      nama <- requiredString(obj, "nama")
      luas <- requiredDouble(obj, "luasHa")
      lokasi <- optionalString(obj, "lokasi")
      keterangan <- optionalString(obj, "keterangan")
    yield Lahan(id, nama, luas, lokasi, keterangan)

  private def qualityName(code: String): String =
    DatabaseStore.qualityPrices().find(_.code == code).map(_.name).getOrElse(code)

  private def dashboardJson(state: AppState): ujson.Obj =
    val totalPanen = totalPanenPeriode(state)
    val totalBiaya = totalBiayaPeriode(state)
    val totalPendapatan = totalPendapatanPeriode(state)
    val totalDistribusi = state.daftarPenjualan
      .filter(_.jenisPenjualan == "otomatis")
      .filter(jual => state.daftarPanen.exists(p => p.id == jual.panenId && p.periodeId == state.periodeAktifId))
      .map(_.jumlahKg)
      .sum
    val stokGudang = state.daftarPanen
      .filter(_.periodeId == state.periodeAktifId)
      .map(panen => sisaStokPanen(state, panen.id))
      .sum

    val qualityPrices = DatabaseStore.qualityPrices()
    val warehouseJson = qualityPrices.map { quality =>
      val weight = state.daftarPanen
        .filter(p => p.periodeId == state.periodeAktifId && p.qualityCode == quality.code)
        .map(p => sisaStokPanen(state, p.id))
        .sum
      ujson.Obj(
        "code" -> quality.code,
        "name" -> quality.name,
        "pricePerKg" -> quality.pricePerKg,
        "weightKg" -> weight
      )
    }

    val lahanJson = state.daftarLahan.map { lahan =>
      val hasilKg = state.daftarPanen
        .filter(p => p.periodeId == state.periodeAktifId && p.lahanId == lahan.id)
        .map(_.jumlahKg)
        .sum
      val (distribusiKg, _) = hitungDistribusi(hasilKg, state.persenDistribusi)
      val produktivitas = hitungProduktivitas(hasilKg, lahan.luasHa)
      ujson.Obj(
        "id" -> lahan.id,
        "nama" -> lahan.nama,
        "luasHa" -> lahan.luasHa,
        "lokasi" -> lahan.lokasi,
        "keterangan" -> lahan.keterangan,
        "hasilKg" -> hasilKg,
        "distribusiKg" -> distribusiKg,
        "produktivitasKgHa" -> produktivitas,
        "kategori" -> kategoriProduktivitas(produktivitas / 1000.0).toString,
        "labaBersih" -> labaBersihPerLahan(state, lahan.id),
        "pupukKg" -> rencanaPupuk(lahan.luasHa),
        "benihKg" -> rencanaBenih(lahan.luasHa)
      )
    }

    val biayaJson = state.daftarBiaya
      .filter(_.periodeId == state.periodeAktifId)
      .map { biaya =>
        val (kategori, detail) = biaya.detail match
          case KategoriBiaya.Pupuk(kg, price) => ("Pupuk", s"$kg kg x Rp${price.toLong}")
          case KategoriBiaya.TenagaKerja(days, wage) => ("Tenaga Kerja", s"$days hari x Rp${wage.toLong}")
          case KategoriBiaya.Perawatan(nominal) => ("Perawatan", s"Rp${nominal.toLong}")
        ujson.Obj(
          "id" -> biaya.id,
          "tanggal" -> biaya.tanggal.toString,
          "lahanNama" -> biaya.lahanId.flatMap(id => state.daftarLahan.find(_.id == id).map(_.nama)).getOrElse("Biaya Umum"),
          "kategori" -> kategori,
          "detail" -> detail,
          "keterangan" -> biaya.keterangan,
          "nominal" -> biaya.hitungTotal
        )
      }

    val panenJson = state.daftarPanen
      .filter(_.periodeId == state.periodeAktifId)
      .map { panen =>
        ujson.Obj(
          "id" -> panen.id,
          "tanggal" -> panen.tanggalPanen.toString,
          "lahanNama" -> state.daftarLahan.find(_.id == panen.lahanId).map(_.nama).getOrElse(panen.lahanId),
          "jumlahKg" -> panen.jumlahKg,
          "qualityCode" -> panen.qualityCode,
          "qualityName" -> qualityName(panen.qualityCode),
          "sisaKg" -> sisaStokPanen(state, panen.id)
        )
      }

    val penjualanJson = state.daftarPenjualan
      .filter(jual => state.daftarPanen.exists(p => p.id == jual.panenId && p.periodeId == state.periodeAktifId))
      .map { jual =>
        ujson.Obj(
          "id" -> jual.id,
          "tanggal" -> jual.tanggal.toString,
          "panenId" -> jual.panenId,
          "jumlahKg" -> jual.jumlahKg,
          "hargaPerKg" -> jual.hargaPerKg,
          "nilaiPenjualan" -> jual.nilaiPenjualan,
          "qualityCode" -> jual.qualityCode,
          "qualityName" -> qualityName(jual.qualityCode),
          "jenisPenjualan" -> jual.jenisPenjualan
        )
      }

    ujson.Obj(
      "periode" -> state.daftarPeriode.find(_.id == state.periodeAktifId).map(_.namaPeriode).getOrElse(state.periodeAktifId),
      "targetPanenKg" -> state.targetPanenKg,
      "persenDistribusi" -> state.persenDistribusi,
      "qualityPrices" -> ujson.Arr(qualityPrices.map(q =>
        ujson.Obj("code" -> q.code, "name" -> q.name, "pricePerKg" -> q.pricePerKg, "month" -> q.month, "year" -> q.year)
      )*),
      "ringkasan" -> ujson.Obj(
        "totalPanenKg" -> totalPanen,
        "totalLuasHa" -> state.daftarLahan.map(_.luasHa).sum,
        "totalBiaya" -> totalBiaya,
        "totalPendapatan" -> totalPendapatan,
        "labaBersih" -> (totalPendapatan - totalBiaya),
        "distribusiKg" -> totalDistribusi,
        "stokKg" -> stokGudang,
        "pupukKg" -> state.daftarLahan.map(l => rencanaPupuk(l.luasHa)).sum,
        "benihKg" -> state.daftarLahan.map(l => rencanaBenih(l.luasHa)).sum,
        "jenisGudang" -> tentukanPenyimpanan(stokGudang).toString,
        "targetTercapai" -> (totalPanen >= state.targetPanenKg),
        "musimMenujuTarget" -> musimMenujuTarget(totalPanen, state.targetPanenKg, totalPanen)
      ),
      "stokGudang" -> ujson.Arr(warehouseJson*),
      "lahan" -> ujson.Arr(lahanJson*),
      "biaya" -> ujson.Arr(biayaJson*),
      "panen" -> ujson.Arr(panenJson*),
      "penjualan" -> ujson.Arr(penjualanJson*)
    )

  @cask.get("/")
  def root(request: cask.Request): cask.Response[String] =
    if authenticated(request) then redirect("/dashboard") else redirect("/login")

  @cask.get("/login")
  def loginPage(request: cask.Request, queryParams: cask.QueryParams): cask.Response[String] =
    if authenticated(request) then redirect(loginNext(queryParams))
    else cask.Response(
      readResource("templates/login.html"),
      200,
      Seq(
        "Content-Type" -> "text/html; charset=utf-8",
        "Cache-Control" -> "no-store"
      )
    )

  private def loginNext(queryParams: cask.QueryParams): String =
    val allowed = Set("/dashboard", "/fields", "/cost", "/harvest", "/sales", "/warehouse", "/about")
    queryParams.value.get("next").flatMap(_.headOption).filter(allowed.contains) match
      case Some("/cost") => "/cost?from=login"
      case Some(target) => target
      case None => "/dashboard"

  @cask.get("/dashboard")
  def dashboardPage(request: cask.Request): cask.Response[String] =
    pageResponse(request, "templates/dashboard.html")

  @cask.get("/cost")
  def costPage(request: cask.Request, queryParams: cask.QueryParams): cask.Response[String] =
    pageResponse(request, "templates/cost.html")

  @cask.get("/fields")
  def fieldsPage(request: cask.Request): cask.Response[String] =
    pageResponse(request, "templates/fields.html")

  @cask.get("/harvest")
  def harvestPage(request: cask.Request): cask.Response[String] =
    pageResponse(request, "templates/harvest.html")

  @cask.get("/sales")
  def salesPage(request: cask.Request): cask.Response[String] =
    pageResponse(request, "templates/sales.html")

  @cask.get("/warehouse")
  def warehousePage(request: cask.Request): cask.Response[String] =
    pageResponse(request, "templates/warehouse.html")

  @cask.get("/about")
  def aboutPage(request: cask.Request): cask.Response[String] =
    pageResponse(request, "templates/about.html")

  @cask.get("/static/:file")
  def staticFile(file: String) =
    val contentType = file.toLowerCase match
      case name if name.endsWith(".css") => "text/css; charset=utf-8"
      case name if name.endsWith(".js") => "application/javascript; charset=utf-8"
      case _ => "application/octet-stream"
    cask.StaticResource(
      s"static/$file",
      getClass.getClassLoader,
      Seq(
        "Content-Type" -> contentType,
        "Cache-Control" -> "no-store"
      )
    )

  @cask.post("/api/login")
  def login(request: cask.Request): cask.Response[String] =
    val formCredentials = formLogin(request)
    val credentials = formCredentials match
      case Some(value) => Right(value)
      case None =>
        parseObject(request).flatMap { obj =>
          for
            username <- requiredString(obj, "username")
            password <- requiredString(obj, "password")
          yield (username, password)
        }

    credentials match
      case Right((username, password)) if DatabaseStore.authenticate(username, password) =>
        val token = UUID.randomUUID().toString
        sessions.put(token, username)
        val cookie = cask.Cookie(
          name = "agripadi_session",
          value = token,
          path = "/",
          httpOnly = true,
          sameSite = "Lax"
        )
        if formCredentials.isDefined then
          redirectWithCookie("/dashboard", cookie)
        else
          jsonResponse(ujson.Obj("ok" -> true, "data" -> ujson.Obj("username" -> username)), cookies = Seq(cookie))
      case Right(_) => error("Username atau password salah.", 401)
      case Left(message) => error(message)

  @cask.post("/api/logout")
  def logout(request: cask.Request): cask.Response[String] =
    request.cookies.get("agripadi_session").foreach(cookie => sessions.remove(cookie.value))
    val cookie = cask.Cookie(
      name = "agripadi_session",
      value = "",
      path = "/",
      maxAge = 0,
      httpOnly = true,
      sameSite = "Lax"
    )
    jsonResponse(ujson.Obj("ok" -> true), cookies = Seq(cookie))

  @cask.get("/api/dashboard")
  def dashboard(request: cask.Request): cask.Response[String] =
    guardedApi(request)(success(dashboardJson(currentState)))

  @cask.post("/api/lahan")
  def createLahan(request: cask.Request): cask.Response[String] =
    guardedApi(request):
      parseObject(request).flatMap(lahanFromJson(_, nextId("L"))).flatMap(lahan =>
        mutateState(tambahLahan(_, lahan))
      ) match
        case Right(state) => success(dashboardJson(state))
        case Left(message) => error(message)

  @cask.put("/api/lahan/:id")
  def updateLahan(id: String, request: cask.Request): cask.Response[String] =
    guardedApi(request):
      parseObject(request).flatMap(lahanFromJson(_, id)).flatMap(lahan =>
        mutateState(ubahLahan(_, lahan))
      ) match
        case Right(state) => success(dashboardJson(state))
        case Left(message) => error(message)

  @cask.delete("/api/lahan/:id")
  def deleteLahan(id: String, request: cask.Request): cask.Response[String] =
    guardedApi(request):
      mutateState(hapusLahan(_, id)) match
        case Right(state) => success(dashboardJson(state))
        case Left(message) => error(message)

  @cask.post("/api/parameter")
  def updateParameter(request: cask.Request): cask.Response[String] =
    guardedApi(request):
      parseObject(request).flatMap { obj =>
        for
          target <- requiredDouble(obj, "targetPanenKg")
          distribution <- requiredDouble(obj, "persenDistribusi")
        yield (target, distribution)
      }.flatMap { case (target, distribution) =>
        if target <= 0 then Left("Target panen harus lebih dari 0 kg.")
        else if distribution < 0 || distribution > 100 then Left("Persentase distribusi harus antara 0 dan 100.")
        else mutateState(state => Right(state.copy(targetPanenKg = target, persenDistribusi = distribution)))
      } match
        case Right(state) => success(dashboardJson(state))
        case Left(message) => error(message)

  @cask.post("/api/panen")
  def createPanen(request: cask.Request): cask.Response[String] =
    guardedApi(request):
      parseObject(request).flatMap { obj =>
        for
          lahanId <- requiredString(obj, "lahanId")
          quantity <- requiredDouble(obj, "jumlahKg")
          price <- requiredInt(obj, "hargaPerKg")
          quality <- requiredString(obj, "qualityCode")
        yield (lahanId, quantity, price, quality)
      }.flatMap { case (lahanId, quantity, price, quality) =>
        if !DatabaseStore.qualityPrices().exists(_.code == quality) then Left("Kualitas padi tidak valid.")
        else
          mutateState(catatPanenDanDistribusi(
            _,
            Panen(nextId("PN"), currentState.periodeAktifId, lahanId, LocalDate.now(), quantity, quality),
            price.toDouble,
            nextId("JL")
          ))
      } match
        case Right(state) => success(dashboardJson(state))
        case Left(message) => error(message)

  @cask.post("/api/penjualan")
  def createPenjualan(request: cask.Request): cask.Response[String] =
    guardedApi(request):
      parseObject(request).flatMap { obj =>
        for
          panenId <- requiredString(obj, "panenId")
          quantity <- requiredInt(obj, "jumlahKg")
          price <- requiredInt(obj, "hargaPerKg")
          quality <- requiredString(obj, "qualityCode")
        yield Penjualan(nextId("JL"), panenId, LocalDate.now(), quantity.toDouble, price.toDouble, quality, "manual")
      }.flatMap(jual => mutateState(catatPenjualan(_, jual))) match
        case Right(state) => success(dashboardJson(state))
        case Left(message) => error(message)

  @cask.post("/api/biaya")
  def createBiaya(request: cask.Request): cask.Response[String] =
    guardedApi(request):
      parseObject(request).flatMap { obj =>
        for
          category <- requiredString(obj, "kategori")
          description <- optionalString(obj, "keterangan")
          lahanId <- optionalString(obj, "lahanId")
          detail <- category match
            case "pupuk" =>
              for
                quantity <- requiredDouble(obj, "jumlah")
                price <- requiredDouble(obj, "harga")
              yield KategoriBiaya.Pupuk(quantity, price)
            case "tenagaKerja" =>
              for
                days <- requiredInt(obj, "hari")
                wage <- requiredDouble(obj, "upah")
              yield KategoriBiaya.TenagaKerja(days, wage)
            case "perawatan" =>
              requiredDouble(obj, "nominal").map(KategoriBiaya.Perawatan.apply)
            case _ => Left("Kategori biaya tidak valid.")
        yield Biaya(
          nextId("B"),
          currentState.periodeAktifId,
          Option(lahanId).filter(_.nonEmpty),
          LocalDate.now(),
          description,
          detail
        )
      }.flatMap(biaya => mutateState(catatBiaya(_, biaya))) match
        case Right(state) => success(dashboardJson(state))
        case Left(message) => error(message)

  initialize()

@main def run(): Unit =
  AgripadiServer.main(Array.empty)
  Thread.sleep(Long.MaxValue)
