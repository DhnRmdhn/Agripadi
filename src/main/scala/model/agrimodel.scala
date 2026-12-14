package model

import java.time.LocalDate

enum KategoriProduktivitas:
  case Tinggi, Sedang, Rendah

enum JenisGudang:
  case GudangUtama, LumbungCadangan

enum KategoriBiaya:
  case Pupuk(kuantitasKg: Double, hargaPerKg: Double)
  case TenagaKerja(jumlahHari: Int, upahPerHari: Double)
  case Perawatan(nominal: Double)

case class PeriodeTanam(
  id: String,
  namaPeriode: String,
  bulanMulai: Int,
  tahunMulai: Int
)

case class Lahan(
  id: String,
  nama: String,
  luasHa: Double,
  lokasi: String,
  keterangan: String = ""
)

case class Biaya(
  id: String,
  periodeId: String,
  lahanId: Option[String],
  tanggal: LocalDate,
  keterangan: String,
  detail: KategoriBiaya
):
  def hitungTotal: Double = detail match
    case KategoriBiaya.Pupuk(kg, harga)        => kg * harga
    case KategoriBiaya.TenagaKerja(hari, upah) => hari * upah
    case KategoriBiaya.Perawatan(nominal)      => nominal

case class Panen(
  id: String,
  periodeId: String,
  lahanId: String,
  tanggalPanen: LocalDate,
  jumlahKg: Double,
  qualityCode: String = "GKP"
)

case class Penjualan(
  id: String,
  panenId: String,
  tanggal: LocalDate,
  jumlahKg: Double,
  hargaPerKg: Double,
  qualityCode: String = "GKP",
  jenisPenjualan: String = "manual"
):
  def nilaiPenjualan: Double = jumlahKg * hargaPerKg

case class AppState(
  periodeAktifId: String,
  daftarPeriode: List[PeriodeTanam],
  daftarLahan: List[Lahan],
  daftarBiaya: List[Biaya],
  daftarPanen: List[Panen],
  daftarPenjualan: List[Penjualan],
  targetPanenKg: Double = 10000.0,
  persenDistribusi: Double = 50.0
)

case class QualityPrice(
  code: String,
  name: String,
  pricePerKg: Double,
  month: Int,
  year: Int
)