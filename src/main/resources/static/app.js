const page = document.body.dataset.page;
let dashboardData = null;
let toastTimer = null;

const formatKg = value => `${Number(value || 0).toLocaleString("id-ID", { maximumFractionDigits: 1 })} kg`;
const formatRp = value => `Rp ${Number(value || 0).toLocaleString("id-ID", { maximumFractionDigits: 0 })}`;
const formatHa = value => `${Number(value || 0).toLocaleString("id-ID", { maximumFractionDigits: 2 })} ha`;

function escapeHtml(value) {
  return String(value).replaceAll("&", "&amp;").replaceAll("<", "&lt;").replaceAll(">", "&gt;").replaceAll('"', "&quot;");
}

function showToast(message, isError = false) {
  const toast = document.querySelector("#toast");
  if (!toast) return;
  toast.textContent = message;
  toast.classList.toggle("is-error", isError);
  toast.classList.add("is-visible");
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => toast.classList.remove("is-visible"), 2600);
}

async function apiRequest(url, options = {}) {
  const response = await fetch(url, options);
  let payload;
  try {
    payload = await response.json();
  } catch {
    throw new Error("Respons server tidak valid.");
  }
  if (!response.ok || !payload.ok) {
    if (response.status === 401) window.location.href = "/login";
    throw new Error(payload.error || "Permintaan gagal.");
  }
  return payload.data;
}

async function loadDashboard() {
  dashboardData = await apiRequest("/api/dashboard");
  return dashboardData;
}

function populateLahan(select, includeGeneral = false) {
  if (!select) return;
  select.innerHTML = `${includeGeneral ? `<option value="">Biaya umum / non-lahan</option>` : `<option value="">Pilih lahan</option>`}${dashboardData.lahan.map(item =>
    `<option value="${escapeHtml(item.id)}">${escapeHtml(item.nama)}</option>`
  ).join("")}`;
}

function populateQuality(select) {
  if (!select) return;
  select.innerHTML = dashboardData.qualityPrices.map(item =>
    `<option value="${escapeHtml(item.code)}">${escapeHtml(item.name)} - ${formatRp(item.pricePerKg)}/kg</option>`
  ).join("");
}

function qualityPrice(code) {
  return Math.round(dashboardData.qualityPrices.find(item => item.code === code)?.pricePerKg || 0);
}

function validateNumericInput(input) {
  const rawValue = input.value.trim();
  if (rawValue === "") {
    input.setCustomValidity("");
    return;
  }

  const value = Number(rawValue);
  if (!Number.isFinite(value) || value < 1) {
    input.setCustomValidity("Nilai minimal adalah 1.");
  } else if (!Number.isInteger(value)) {
    input.setCustomValidity("Gunakan bilangan bulat.");
  } else {
    input.setCustomValidity("");
  }
}

function configureNumericValidation() {
  document.querySelectorAll('input[type="number"]').forEach(input => {
    input.min = "1";
    input.step = "1";
    input.addEventListener("input", () => validateNumericInput(input));
    input.addEventListener("blur", () => validateNumericInput(input));
    validateNumericInput(input);
  });
}

async function loginPage() {
  const form = document.querySelector("#login-form");
  form.addEventListener("submit", async event => {
    event.preventDefault();
    const error = document.querySelector("#login-error");
    error.hidden = true;
    try {
      await apiRequest("/api/login", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          username: document.querySelector("#login-username").value,
          password: document.querySelector("#login-password").value
        })
      });
      const next = new URLSearchParams(window.location.search).get("next");
      const allowedPages = new Set([
        "/dashboard", "/fields", "/cost", "/harvest", "/sales", "/warehouse", "/about"
      ]);
      const destination = allowedPages.has(next) ? next : "/dashboard";
      window.location.href = destination === "/cost" ? "/cost?from=login" : destination;
    } catch (requestError) {
      error.textContent = requestError.message;
      error.hidden = false;
    }
  });
}

async function dashboardPage() {
  try {
    const data = await loadDashboard();
    const summary = data.ringkasan;
    document.querySelector("#target-input").value = data.targetPanenKg;
    document.querySelector("#distribution-input").value = data.persenDistribusi;
    document.querySelector("#stat-panen").textContent = formatKg(summary.totalPanenKg);
    document.querySelector("#stat-area").textContent = `Luas lahan ${formatHa(summary.totalLuasHa)}`;
    document.querySelector("#stat-distribusi").textContent = formatKg(summary.distribusiKg);
    document.querySelector("#stat-stok").textContent = formatKg(summary.stokKg);
    document.querySelector("#stat-gudang").textContent = summary.jenisGudang === "GudangUtama" ? "Gudang Utama" : "Lumbung Cadangan";
    document.querySelector("#stat-biaya").textContent = formatRp(summary.totalBiaya);
    document.querySelector("#stat-pendapatan").textContent = formatRp(summary.totalPendapatan);
    document.querySelector("#stat-laba").textContent = formatRp(summary.labaBersih);
    document.querySelector("#stat-input").textContent = formatKg(summary.pupukKg);
    document.querySelector("#stat-benih").textContent = `Benih ${formatKg(summary.benihKg)}`;
    document.querySelector("#stat-target").textContent = summary.targetTercapai ? "Target tercapai" : "Belum tercapai";
    document.querySelector("#stat-target-detail").textContent = summary.targetTercapai ? "Produksi memenuhi target" : `${summary.musimMenujuTarget} musim tambahan`;
  } catch (error) {
    showToast(error.message, true);
  }

  if (document.body.dataset.dashboardBound !== "true") {
    document.body.dataset.dashboardBound = "true";
    document.querySelector("#toggle-parameter").addEventListener("click", () => {
      document.querySelector("#parameter-panel").hidden = !document.querySelector("#parameter-panel").hidden;
    });
    document.querySelector("#parameter-form").addEventListener("submit", async event => {
      event.preventDefault();
      try {
        dashboardData = await apiRequest("/api/parameter", {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({
            targetPanenKg: Number(document.querySelector("#target-input").value),
            persenDistribusi: Number(document.querySelector("#distribution-input").value)
          })
        });
        document.querySelector("#parameter-panel").hidden = true;
        showToast("Parameter berhasil disimpan.");
        await dashboardPage();
      } catch (error) {
        showToast(error.message, true);
      }
    });
  }
}

async function fieldsPage() {
  try {
    await loadDashboard();
    renderFields(dashboardData.lahan);
  } catch (error) {
    showToast(error.message, true);
  }

  if (document.body.dataset.fieldsBound !== "true") {
    document.body.dataset.fieldsBound = "true";
    document.querySelector("#open-lahan").addEventListener("click", () => openLahanModal());
    document.querySelector("#lahan-form").addEventListener("submit", saveLahan);
    document.querySelectorAll("[data-close]").forEach(button =>
      button.addEventListener("click", () => document.querySelector(`#${button.dataset.close}`).close())
    );
  }
}

function renderFields(fields) {
  const list = document.querySelector("#field-list");
  if (!fields.length) {
    list.innerHTML = `<div class="empty-state">Belum ada lahan.</div>`;
    return;
  }
  list.innerHTML = fields.map((field, index) => `
    <article class="field-card">
      <button class="field-summary" type="button">
        <span class="field-number">${index + 1}</span>
        <span><strong>${escapeHtml(field.nama)}</strong><small>${formatHa(field.luasHa)} · ${escapeHtml(field.lokasi || "-")}</small></span>
        <span class="field-profit">${formatRp(field.labaBersih)}<small>Laba bersih</small></span>
        <span class="chevron">⌄</span>
      </button>
      <div class="field-detail">
        <div class="detail-item"><span>HASIL PANEN</span><strong>${formatKg(field.hasilKg)}</strong></div>
        <div class="detail-item"><span>TOTAL DISTRIBUSI</span><strong>${formatKg(field.distribusiKg)}</strong></div>
        <div class="detail-item"><span>PRODUKTIVITAS</span><strong>${formatKg(field.produktivitasKgHa)} / ha</strong></div>
        <div class="detail-item"><span>KATEGORI</span><strong>${escapeHtml(field.kategori)}</strong></div>
      </div>
      <div class="field-actions"><button class="action-button" type="button" data-edit="${escapeHtml(field.id)}">Edit</button><button class="action-button danger" type="button" data-delete="${escapeHtml(field.id)}">Hapus</button></div>
    </article>
  `).join("");
  list.querySelectorAll(".field-summary").forEach(button => button.addEventListener("click", () => button.closest(".field-card").classList.toggle("is-open")));
  list.querySelectorAll("[data-edit]").forEach(button => button.addEventListener("click", () => openLahanModal(dashboardData.lahan.find(item => item.id === button.dataset.edit))));
  list.querySelectorAll("[data-delete]").forEach(button => button.addEventListener("click", () => deleteLahan(button.dataset.delete)));
}

function openLahanModal(field = null) {
  document.querySelector("#lahan-id").value = field?.id || "";
  document.querySelector("#lahan-name").value = field?.nama || "";
  document.querySelector("#lahan-area").value = field?.luasHa || "";
  document.querySelector("#lahan-location").value = field?.lokasi || "";
  document.querySelector("#lahan-description").value = field?.keterangan || "";
  document.querySelector("#lahan-modal-title").textContent = field ? "Edit Lahan" : "Tambah Lahan";
  document.querySelector("#lahan-modal").showModal();
}

async function saveLahan(event) {
  event.preventDefault();
  const id = document.querySelector("#lahan-id").value;
  const payload = {
    nama: document.querySelector("#lahan-name").value,
    luasHa: Number(document.querySelector("#lahan-area").value),
    lokasi: document.querySelector("#lahan-location").value,
    keterangan: document.querySelector("#lahan-description").value
  };
  try {
    dashboardData = await apiRequest(id ? `/api/lahan/${encodeURIComponent(id)}` : "/api/lahan", {
      method: id ? "PUT" : "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(payload)
    });
    document.querySelector("#lahan-modal").close();
    await fieldsPage();
    showToast("Lahan berhasil disimpan.");
  } catch (error) {
    showToast(error.message, true);
  }
}

async function deleteLahan(id) {
  if (!window.confirm("Hapus lahan ini?")) return;
  try {
    dashboardData = await apiRequest(`/api/lahan/${encodeURIComponent(id)}`, { method: "DELETE" });
    await fieldsPage();
    showToast("Lahan berhasil dihapus.");
  } catch (error) {
    showToast(error.message, true);
  }
}

async function costPage() {
  try {
    await loadDashboard();
    populateLahan(document.querySelector("#cost-lahan"), true);
    renderCosts(dashboardData.biaya);
  } catch (error) {
    showToast(error.message, true);
  }
  const updateCostFields = () => {
    const category = document.querySelector("#cost-category").value;
    const pupukQuantity = document.querySelector("#cost-pupuk-quantity");
    const pupukPrice = document.querySelector("#cost-pupuk-price");
    const workDays = document.querySelector("#cost-work-days");
    const workWage = document.querySelector("#cost-work-wage");
    const careNominal = document.querySelector("#cost-care-nominal");
    pupukQuantity.required = category === "pupuk";
    pupukPrice.required = category === "pupuk";
    workDays.required = category === "tenagaKerja";
    workWage.required = category === "tenagaKerja";
    careNominal.required = category === "perawatan";
    document.querySelector("#cost-pupuk").hidden = category !== "pupuk";
    document.querySelector("#cost-work").hidden = category !== "tenagaKerja";
    document.querySelector("#cost-care").hidden = category !== "perawatan";
  };
  document.querySelector("#cost-category").addEventListener("change", event => {
    const category = event.target.value;
    updateCostFields(category);
  });
  updateCostFields();
  document.querySelector("#cost-form").addEventListener("submit", async event => {
    event.preventDefault();
    const category = document.querySelector("#cost-category").value;
    const payload = { kategori: category, lahanId: document.querySelector("#cost-lahan").value, keterangan: document.querySelector("#cost-description").value };
    if (category === "pupuk") {
      payload.jumlah = Number(document.querySelector("#cost-pupuk-quantity").value);
      payload.harga = Number(document.querySelector("#cost-pupuk-price").value);
    } else if (category === "tenagaKerja") {
      payload.hari = Number(document.querySelector("#cost-work-days").value);
      payload.upah = Number(document.querySelector("#cost-work-wage").value);
    } else payload.nominal = Number(document.querySelector("#cost-care-nominal").value);
    try {
      dashboardData = await apiRequest("/api/biaya", { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify(payload) });
      renderCosts(dashboardData.biaya);
      event.target.reset();
      updateCostFields();
      showToast("Biaya berhasil dicatat.");
    } catch (error) {
      showToast(error.message, true);
    }
  });
}

function renderCosts(costs) {
  document.querySelector("#cost-count").textContent = `${costs.length} transaksi`;
  document.querySelector("#cost-list").innerHTML = costs.length ? costs.map(cost =>
    `<tr><td>${escapeHtml(cost.tanggal)}</td><td>${escapeHtml(cost.lahanNama)}</td><td>${escapeHtml(cost.kategori)}</td><td>${escapeHtml(cost.keterangan || cost.detail)}</td><td><strong>${formatRp(cost.nominal)}</strong></td></tr>`
  ).join("") : `<tr><td colspan="5" class="empty-state">Belum ada biaya.</td></tr>`;
}

async function harvestPage() {
  try {
    await loadDashboard();
    populateLahan(document.querySelector("#harvest-lahan"));
    populateQuality(document.querySelector("#harvest-quality"));
    const quality = document.querySelector("#harvest-quality");
    const price = document.querySelector("#harvest-price");
    quality.addEventListener("change", () => price.value = qualityPrice(quality.value));
    price.value = qualityPrice(quality.value);
    document.querySelector("#harvest-distribution").textContent = `Persentase distribusi aktif: ${dashboardData.persenDistribusi}%`;
    renderHarvest(dashboardData.panen);
  } catch (error) {
    showToast(error.message, true);
  }
  document.querySelector("#harvest-form").addEventListener("submit", async event => {
    event.preventDefault();
    try {
      dashboardData = await apiRequest("/api/panen", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          lahanId: document.querySelector("#harvest-lahan").value,
          jumlahKg: Number(document.querySelector("#harvest-quantity").value),
          qualityCode: document.querySelector("#harvest-quality").value,
          hargaPerKg: Number(document.querySelector("#harvest-price").value)
        })
      });
      renderHarvest(dashboardData.panen);
      event.target.reset();
      document.querySelector("#harvest-price").value = qualityPrice(document.querySelector("#harvest-quality").value);
      showToast("Panen dan distribusi otomatis berhasil dicatat.");
    } catch (error) {
      showToast(error.message, true);
    }
  });
}

function renderHarvest(panen) {
  document.querySelector("#harvest-list").innerHTML = panen.length ? panen.map(item =>
    `<article class="mini-card"><strong>${escapeHtml(item.lahanNama)}</strong><span>${formatKg(item.jumlahKg)} · ${escapeHtml(item.qualityName)}</span><small>Stok gudang: ${formatKg(item.sisaKg)}</small></article>`
  ).join("") : `<div class="empty-state">Belum ada panen.</div>`;
}

async function salesPage() {
  try {
    await loadDashboard();
    const batch = document.querySelector("#sales-batch");
    const quality = document.querySelector("#sales-quality");
    const price = document.querySelector("#sales-price");
    const available = dashboardData.panen.filter(item => item.sisaKg > 0);
    batch.innerHTML = available.length ? available.map(item =>
      `<option value="${escapeHtml(item.id)}" data-quality="${escapeHtml(item.qualityCode)}">${escapeHtml(item.lahanNama)} - ${escapeHtml(item.qualityName)} (${formatKg(item.sisaKg)} gudang)</option>`
    ).join("") : `<option value="">Tidak ada stok gudang</option>`;
    populateQuality(quality);
    const syncBatch = () => {
      const selected = batch.options[batch.selectedIndex];
      if (!selected) return;
      quality.value = selected.dataset.quality || quality.value;
      price.value = qualityPrice(quality.value);
    };
    batch.addEventListener("change", syncBatch);
    quality.addEventListener("change", () => price.value = qualityPrice(quality.value));
    syncBatch();
    renderSales(dashboardData.penjualan);
  } catch (error) {
    showToast(error.message, true);
  }
  const salesForm = document.querySelector("#sales-form");
  if (salesForm.dataset.bound !== "true") {
    salesForm.dataset.bound = "true";
    salesForm.addEventListener("submit", async event => {
      event.preventDefault();
      try {
        dashboardData = await apiRequest("/api/penjualan", {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({
            panenId: document.querySelector("#sales-batch").value,
            jumlahKg: Number(document.querySelector("#sales-quantity").value),
            qualityCode: document.querySelector("#sales-quality").value,
            hargaPerKg: Number(document.querySelector("#sales-price").value)
          })
        });
        renderSales(dashboardData.penjualan);
        showToast("Penjualan stok gudang berhasil dicatat.");
        await salesPage();
      } catch (error) {
        showToast(error.message, true);
      }
    });
  }
}

function renderSales(sales) {
  document.querySelector("#sales-list").innerHTML = sales.length ? sales.map(item =>
    `<article class="mini-card"><strong>${formatKg(item.jumlahKg)} · ${escapeHtml(item.qualityName)}</strong><span>${formatRp(item.hargaPerKg)} / kg</span><small>${item.jenisPenjualan === "otomatis" ? "Distribusi otomatis" : "Penjualan gudang"} · ${formatRp(item.nilaiPenjualan)}</small></article>`
  ).join("") : `<div class="empty-state">Belum ada penjualan.</div>`;
}

async function warehousePage() {
  try {
    const data = await loadDashboard();
    document.querySelector("#warehouse-total").textContent = formatKg(data.ringkasan.stokKg);
    document.querySelector("#warehouse-list").innerHTML = data.stokGudang.map(item =>
      `<article class="stat-card"><span class="stat-icon">${escapeHtml(item.code)}</span><span class="stat-label">${escapeHtml(item.name)}</span><strong>${formatKg(item.weightKg)}</strong><small>Patokan ${formatRp(item.pricePerKg)} / kg</small></article>`
    ).join("");
  } catch (error) {
    showToast(error.message, true);
  }
}

async function logout() {
  try {
    await apiRequest("/api/logout", { method: "POST" });
  } finally {
    window.location.href = "/login";
  }
}

document.querySelectorAll("[data-action='logout']").forEach(button => button.addEventListener("click", logout));

configureNumericValidation();

if (page === "login") loginPage();
if (page === "dashboard") dashboardPage();
if (page === "fields") fieldsPage();
if (page === "cost") costPage();
if (page === "harvest") harvestPage();
if (page === "sales") salesPage();
if (page === "warehouse") warehousePage();
