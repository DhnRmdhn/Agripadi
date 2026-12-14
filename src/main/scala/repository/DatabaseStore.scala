package repository

import model.*

import java.nio.charset.StandardCharsets
import java.nio.file.{Files, Path}
import java.security.MessageDigest
import java.sql.{Connection, DriverManager, PreparedStatement, ResultSet}
import java.time.LocalDate
import scala.io.Source

object DatabaseStore:

  private val databasePath =
    Path.of(System.getProperty("agripadi.db", "data/agripadi.db")).toAbsolutePath

  private def connection(): Connection =
    Files.createDirectories(databasePath.getParent)
    Class.forName("org.sqlite.JDBC")
    DriverManager.getConnection(s"jdbc:sqlite:$databasePath")

  private def execute(connection: Connection, sql: String): Unit =
    val statement = connection.createStatement()
    try statement.execute(sql)
    finally statement.close()

  private def setParams(statement: PreparedStatement, values: Any*): Unit =
    values.zipWithIndex.foreach { case (value, index) =>
      val position = index + 1
      value match
        case null => statement.setObject(position, null)
        case value: String => statement.setString(position, value)
        case value: Double => statement.setDouble(position, value)
        case value: Int => statement.setInt(position, value)
        case value: LocalDate => statement.setString(position, value.toString)
        case value => statement.setObject(position, value)
    }

  private def query[T](connection: Connection, sql: String)(read: ResultSet => T): List[T] =
    val statement = connection.createStatement()
    try
      val result = statement.executeQuery(sql)
      val rows = scala.collection.mutable.ListBuffer.empty[T]
      while result.next() do rows += read(result)
      rows.toList
    finally statement.close()

  private def hashPassword(password: String): String =
    MessageDigest.getInstance("SHA-256")
      .digest(password.getBytes(StandardCharsets.UTF_8))
      .map(byte => f"${byte & 0xff}%02x")
      .mkString

  private def seedQualityPrices(connection: Connection): Unit =
    val stream = getClass.getClassLoader.getResourceAsStream("data/harga-gabah.csv")
    if stream == null then throw new IllegalStateException("Dataset harga gabah tidak ditemukan.")
    val source = Source.fromInputStream(stream, "UTF-8")
    try
      val rows = source.getLines().toList
      val desired = Map(
        "Harga Gabah Kering Panen (GKP) (Rp/Kg)" -> ("GKP", "Gabah Kering Panen"),
        "Harga Gabah Kering Giling (GKG) (Rp/Kg)" -> ("GKG", "Gabah Kering Giling"),
        "Harga Gabah Luar Kualitas (Rp/Kg)" -> ("GKL", "Gabah Luar Kualitas")
      )
      val insert = connection.prepareStatement(
        """INSERT INTO quality_prices(code, name, price_per_kg, month, year)
          |VALUES (?, ?, ?, 12, 2024)
          |ON CONFLICT(code) DO UPDATE SET
          |name = excluded.name,
          |price_per_kg = excluded.price_per_kg,
          |month = excluded.month,
          |year = excluded.year""".stripMargin
      )
      try
        rows.foreach { line =>
          val columns = line.replace("\uFEFF", "").split(",", -1)
          if columns.nonEmpty then
            desired.get(columns.head.trim).foreach { case (code, name) =>
              if columns.length > 12 then
                columns(12).trim.toDoubleOption.foreach { price =>
                  setParams(insert, code, name, price)
                  insert.executeUpdate()
                }
            }
        }
      finally insert.close()
    finally source.close()

  def initialize(): Unit =
    val db = connection()
    try
      execute(db, "PRAGMA foreign_keys = ON")
      execute(db, "CREATE TABLE IF NOT EXISTS settings (id INTEGER PRIMARY KEY, target_panen_kg REAL NOT NULL, percent_distribution REAL NOT NULL)")
      execute(db, "CREATE TABLE IF NOT EXISTS periods (id TEXT PRIMARY KEY, name TEXT NOT NULL, start_month INTEGER NOT NULL, start_year INTEGER NOT NULL)")
      execute(db, "CREATE TABLE IF NOT EXISTS lahan (id TEXT PRIMARY KEY, name TEXT NOT NULL, area_ha REAL NOT NULL, location TEXT NOT NULL, description TEXT NOT NULL)")
      execute(db, "CREATE TABLE IF NOT EXISTS biaya (id TEXT PRIMARY KEY, period_id TEXT NOT NULL, lahan_id TEXT, date TEXT NOT NULL, description TEXT NOT NULL, category TEXT NOT NULL, quantity REAL NOT NULL, unit_price REAL NOT NULL, nominal REAL NOT NULL)")
      execute(db, "CREATE TABLE IF NOT EXISTS panen (id TEXT PRIMARY KEY, period_id TEXT NOT NULL, lahan_id TEXT NOT NULL, date TEXT NOT NULL, quantity_kg REAL NOT NULL, quality_code TEXT NOT NULL)")
      execute(db, "CREATE TABLE IF NOT EXISTS penjualan (id TEXT PRIMARY KEY, panen_id TEXT NOT NULL, date TEXT NOT NULL, quantity_kg REAL NOT NULL, price_per_kg REAL NOT NULL, quality_code TEXT NOT NULL, sale_type TEXT NOT NULL)")
      execute(db, "CREATE TABLE IF NOT EXISTS quality_prices (code TEXT PRIMARY KEY, name TEXT NOT NULL, price_per_kg REAL NOT NULL, month INTEGER NOT NULL, year INTEGER NOT NULL)")
      execute(db, "CREATE TABLE IF NOT EXISTS users (username TEXT PRIMARY KEY, password_hash TEXT NOT NULL)")

      val settingsCount = query(db, "SELECT COUNT(*) AS count FROM settings")(_.getInt("count")).head
      if settingsCount == 0 then
        execute(db, "INSERT INTO settings(id, target_panen_kg, percent_distribution) VALUES (1, 50000, 50)")

      val periodCount = query(db, "SELECT COUNT(*) AS count FROM periods")(_.getInt("count")).head
      if periodCount == 0 then
        execute(db, "INSERT INTO periods(id, name, start_month, start_year) VALUES ('P1', 'Musim Tanam 2026', 10, 2026)")

      val lahanCount = query(db, "SELECT COUNT(*) AS count FROM lahan")(_.getInt("count")).head
      if lahanCount == 0 then
        execute(db, "INSERT INTO lahan(id, name, area_ha, location, description) VALUES ('L1', 'Sawah Blok Utara', 1.5, 'Sumbersari', 'Blok dekat saluran utama')")
        execute(db, "INSERT INTO lahan(id, name, area_ha, location, description) VALUES ('L2', 'Sawah Blok Selatan', 2.0, 'Patrang', 'Blok area selatan')")

      val userCount = query(db, "SELECT COUNT(*) AS count FROM users")(_.getInt("count")).head
      if userCount == 0 then
        val statement = db.prepareStatement("INSERT INTO users(username, password_hash) VALUES (?, ?)")
        try
          setParams(statement, "admin", hashPassword("admin"))
          statement.executeUpdate()
        finally statement.close()

      seedQualityPrices(db)
    finally db.close()

  def loadState(): AppState =
    val db = connection()
    try
      val settings = query(db, "SELECT target_panen_kg, percent_distribution FROM settings WHERE id = 1")(row =>
        (row.getDouble("target_panen_kg"), row.getDouble("percent_distribution"))
      ).headOption.getOrElse((50000.0, 50.0))

      val periods = query(db, "SELECT id, name, start_month, start_year FROM periods")(row =>
        PeriodeTanam(row.getString("id"), row.getString("name"), row.getInt("start_month"), row.getInt("start_year"))
      )

      val lahan = query(db, "SELECT id, name, area_ha, location, description FROM lahan")(row =>
        Lahan(row.getString("id"), row.getString("name"), row.getDouble("area_ha"), row.getString("location"), row.getString("description"))
      )

      val biaya = query(db, "SELECT id, period_id, lahan_id, date, description, category, quantity, unit_price, nominal FROM biaya")(row =>
        val category = row.getString("category") match
          case "pupuk" => KategoriBiaya.Pupuk(row.getDouble("quantity"), row.getDouble("unit_price"))
          case "tenagaKerja" => KategoriBiaya.TenagaKerja(row.getInt("quantity"), row.getDouble("unit_price"))
          case "perawatan" => KategoriBiaya.Perawatan(row.getDouble("nominal"))
          case other => throw new IllegalStateException(s"Kategori biaya tidak dikenal: $other")
        Biaya(
          row.getString("id"),
          row.getString("period_id"),
          Option(row.getString("lahan_id")),
          LocalDate.parse(row.getString("date")),
          row.getString("description"),
          category
        )
      )

      val panen = query(db, "SELECT id, period_id, lahan_id, date, quantity_kg, quality_code FROM panen")(row =>
        Panen(
          row.getString("id"),
          row.getString("period_id"),
          row.getString("lahan_id"),
          LocalDate.parse(row.getString("date")),
          row.getDouble("quantity_kg"),
          row.getString("quality_code")
        )
      )

      val penjualan = query(db, "SELECT id, panen_id, date, quantity_kg, price_per_kg, quality_code, sale_type FROM penjualan")(row =>
        Penjualan(
          row.getString("id"),
          row.getString("panen_id"),
          LocalDate.parse(row.getString("date")),
          row.getDouble("quantity_kg"),
          row.getDouble("price_per_kg"),
          row.getString("quality_code"),
          row.getString("sale_type")
        )
      )

      AppState(
        periods.headOption.map(_.id).getOrElse("P1"),
        periods,
        lahan,
        biaya,
        panen,
        penjualan,
        settings._1,
        settings._2
      )
    finally db.close()

  def saveState(state: AppState): Unit =
    val db = connection()
    try
      db.setAutoCommit(false)
      execute(db, "DELETE FROM penjualan")
      execute(db, "DELETE FROM biaya")
      execute(db, "DELETE FROM panen")
      execute(db, "DELETE FROM lahan")
      execute(db, "DELETE FROM periods")

      state.daftarPeriode.foreach { period =>
        val statement = db.prepareStatement("INSERT INTO periods(id, name, start_month, start_year) VALUES (?, ?, ?, ?)")
        try
          setParams(statement, period.id, period.namaPeriode, period.bulanMulai, period.tahunMulai)
          statement.executeUpdate()
        finally statement.close()
      }

      state.daftarLahan.foreach { lahan =>
        val statement = db.prepareStatement("INSERT INTO lahan(id, name, area_ha, location, description) VALUES (?, ?, ?, ?, ?)")
        try
          setParams(statement, lahan.id, lahan.nama, lahan.luasHa, lahan.lokasi, lahan.keterangan)
          statement.executeUpdate()
        finally statement.close()
      }

      state.daftarBiaya.foreach { biaya =>
        val (category, quantity, unitPrice, nominal) = biaya.detail match
          case KategoriBiaya.Pupuk(kg, price) => ("pupuk", kg, price, kg * price)
          case KategoriBiaya.TenagaKerja(days, wage) => ("tenagaKerja", days.toDouble, wage, days * wage)
          case KategoriBiaya.Perawatan(value) => ("perawatan", 0.0, 0.0, value)
        val statement = db.prepareStatement(
          "INSERT INTO biaya(id, period_id, lahan_id, date, description, category, quantity, unit_price, nominal) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)"
        )
        try
          setParams(statement, biaya.id, biaya.periodeId, biaya.lahanId.orNull, biaya.tanggal, biaya.keterangan, category, quantity, unitPrice, nominal)
          statement.executeUpdate()
        finally statement.close()
      }

      state.daftarPanen.foreach { panen =>
        val statement = db.prepareStatement("INSERT INTO panen(id, period_id, lahan_id, date, quantity_kg, quality_code) VALUES (?, ?, ?, ?, ?, ?)")
        try
          setParams(statement, panen.id, panen.periodeId, panen.lahanId, panen.tanggalPanen, panen.jumlahKg, panen.qualityCode)
          statement.executeUpdate()
        finally statement.close()
      }

      state.daftarPenjualan.foreach { jual =>
        val statement = db.prepareStatement(
          "INSERT INTO penjualan(id, panen_id, date, quantity_kg, price_per_kg, quality_code, sale_type) VALUES (?, ?, ?, ?, ?, ?, ?)"
        )
        try
          setParams(statement, jual.id, jual.panenId, jual.tanggal, jual.jumlahKg, jual.hargaPerKg, jual.qualityCode, jual.jenisPenjualan)
          statement.executeUpdate()
        finally statement.close()
      }

      val settings = db.prepareStatement(
        "UPDATE settings SET target_panen_kg = ?, percent_distribution = ? WHERE id = 1"
      )
      try
        setParams(settings, state.targetPanenKg, state.persenDistribusi)
        settings.executeUpdate()
      finally settings.close()

      db.commit()
    catch
      case error: Throwable =>
        db.rollback()
        throw error
    finally db.close()

  def qualityPrices(): List[QualityPrice] =
    val db = connection()
    try
      query(db, "SELECT code, name, price_per_kg, month, year FROM quality_prices ORDER BY code")(row =>
        QualityPrice(row.getString("code"), row.getString("name"), row.getDouble("price_per_kg"), row.getInt("month"), row.getInt("year"))
      )
    finally db.close()

  def authenticate(username: String, password: String): Boolean =
    val db = connection()
    try
      val statement = db.prepareStatement("SELECT password_hash FROM users WHERE username = ?")
      try
        setParams(statement, username)
        val result = statement.executeQuery()
        result.next() && result.getString("password_hash") == hashPassword(password)
      finally statement.close()
    finally db.close()
