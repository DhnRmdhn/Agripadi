const dashboardApi = "/api/dashboard";

const elements = {
  period: document.querySelector("#period-label"),
  targetInput: document.querySelector("#target-input"),
  distributionInput: document.querySelector("#distribution-input"),
  parameterPanel: document.querySelector("#parameter-panel"),
  fieldList: document.querySelector("#field-list"),
  fieldCount: document.querySelector("#field-count"),
  modal: document.querySelector("#lahan-modal"),
  form: document.querySelector("#lahan-form"),
  modalTitle: document.querySelector("#modal-title"),
  toast: document.querySelector("#toast")
};

let dashboardData = null;
let toastTimer = null;

const formatKg = value => `${Number(value || 0).toLocaleString("id-ID", { maximumFractionDigits: 1 })} kg`;
const formatHa = value => `${Number(value || 0).toLocaleString("id-ID", { maximumFractionDigits: 2 })} ha`;
const formatRp = value => `Rp ${Number(value || 0).toLocaleString("id-ID", { maximumFractionDigits: 0 })}`;

function showToast(message, isError = false) {
  elements.toast.textContent = message;
  elements.toast.classList.toggle("is-error", isError);
  elements.toast.classList.add("is-visible");
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => elements.toast.classList.remove("is-visible"), 2600);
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
    throw new Error(payload.error || "Permintaan gagal.");
  }
  return payload.data;
}

async function loadDashboard() {
  try {
    dashboardData = await apiRequest(dashboardApi);
    renderDashboard(dashboardData);
  } catch (error) {
    elements.fieldList.innerHTML = `<div class="empty-state">${error.message}</div>`;
    showToast(error.message, true);
  }
}

function renderDashboard(data) {
  const summary = data.ringkasan;
  elements.period.textContent = data.periode;
  elements.targetInput.value = data.targetPanenKg;
  elements.distributionInput.value = data.persenDistribusi;

  document.querySelector("#stat-panen").textContent = formatKg(summary.totalPanenKg);
  document.querySelector("#stat-area").textContent = `Luas lahan ${formatHa(summary.totalLuasHa)}`;
  document.querySelector("#stat-biaya").textContent = formatRp(summary.totalBiaya);
  document.querySelector("#stat-pendapatan").textContent = formatRp(summary.totalPendapatan);
  document.querySelector("#stat-laba").textContent = formatRp(summary.labaBersih);
  document.querySelector("#stat-distribusi").textContent = formatKg(summary.distribusiKg);
  document.querySelector("#stat-distribusi-percent").textContent = `Alokasi pasar ${data.persenDistribusi}%`;
  document.querySelector("#stat-stok").textContent = formatKg(summary.stokKg);
  document.querySelector("#stat-gudang").textContent = `Rekomendasi ${storageLabel(summary.jenisGudang)}`;
  document.querySelector("#stat-input").textContent = formatKg(summary.pupukKg);
  document.querySelector("#stat-benih").textContent = `Benih ${formatKg(summary.benihKg)}`;
  document.querySelector("#stat-target").textContent = summary.targetTercapai ? "Target tercapai" : "Belum tercapai";
  document.querySelector("#stat-target-detail").textContent = summary.targetTercapai
    ? "Produksi telah memenuhi target"
    : `${summary.musimMenujuTarget} musim tambahan diproyeksikan`;

  document.querySelector("#storage-name").textContent = storageLabel(summary.jenisGudang);
  document.querySelector("#storage-detail").textContent = `${formatKg(summary.stokKg)} disimpan setelah distribusi pasar.`;
  document.querySelector("#storage-target").textContent = formatKg(data.targetPanenKg);
  document.querySelector("#storage-distribution").textContent = `${data.persenDistribusi}%`;

  renderFields(data.lahan);
}

function storageLabel(name) {
  return {
    GudangUtama: "Gudang Utama",
    LumbungCadangan: "Lumbung Cadangan"
  }[name] || name;
}

function renderFields(fields) {
  elements.fieldCount.textContent = `${fields.length} lahan terdaftar`;
  if (fields.length === 0) {
    elements.fieldList.innerHTML = `<div class="empty-state">Belum ada lahan. Tambahkan lahan pertama untuk mulai mengelola produksi.</div>`;
    return;
  }

  elements.fieldList.innerHTML = fields.map((field, index) => `
    <article class="field-card" data-id="${escapeHtml(field.id)}">
      <button class="field-summary" type="button" aria-expanded="false">
        <span class="field-number">${index + 1}</span>
        <span class="field-name">
          <strong>${escapeHtml(field.nama)}</strong>
          <small>${formatHa(field.luasHa)} · ${escapeHtml(field.lokasi || "Lokasi belum diisi")}</small>
        </span>
        <span class="field-profit">${formatRp(field.labaBersih)}<small>Laba bersih</small></span>
        <span class="chevron" aria-hidden="true">⌄</span>
      </button>
      <div class="field-detail">
        <div class="detail-item"><span>HASIL PANEN</span><strong>${formatKg(field.hasilKg)}</strong></div>
        <div class="detail-item"><span>PRODUKTIVITAS</span><strong>${formatKg(field.produktivitasKgHa)} / ha</strong></div>
        <div class="detail-item"><span>KATEGORI</span><strong>${escapeHtml(field.kategori)}</strong></div>
        <div class="detail-item"><span>RENCANA INPUT</span><strong>Pupuk ${formatKg(field.pupukKg)} · Benih ${formatKg(field.benihKg)}</strong></div>
      </div>
      <div class="field-actions">
        <button class="action-button" type="button" data-action="edit">Edit Lahan</button>
        <button class="action-button action-button-danger" type="button" data-action="delete">Hapus</button>
      </div>
    </article>
  `).join("");

  elements.fieldList.querySelectorAll(".field-summary").forEach(button => {
    button.addEventListener("click", () => {
      const card = button.closest(".field-card");
      const open = card.classList.toggle("is-open");
      button.setAttribute("aria-expanded", String(open));
    });
  });

  elements.fieldList.querySelectorAll("[data-action]").forEach(button => {
    button.addEventListener("click", event => {
      event.stopPropagation();
      const card = button.closest(".field-card");
      const field = dashboardData.lahan.find(item => item.id === card.dataset.id);
      if (button.dataset.action === "edit") openLahanModal(field);
      if (button.dataset.action === "delete") deleteLahan(field);
    });
  });
}

function escapeHtml(value) {
  return String(value)
    .replaceAll("&", "&amp;")
    .replaceAll("<", "&lt;")
    .replaceAll(">", "&gt;")
    .replaceAll('"', "&quot;");
}

function openLahanModal(field = null) {
  elements.form.reset();
  document.querySelector("#lahan-id").value = field?.id || "";
  document.querySelector("#lahan-name").value = field?.nama || "";
  document.querySelector("#lahan-area").value = field?.luasHa || "";
  document.querySelector("#lahan-location").value = field?.lokasi || "";
  document.querySelector("#lahan-description").value = field?.keterangan || "";
  elements.modalTitle.textContent = field ? "Edit Lahan" : "Tambah Lahan";
  elements.modal.showModal();
}

function closeLahanModal() {
  elements.modal.close();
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
  const url = id ? `/api/lahan/${encodeURIComponent(id)}` : "/api/lahan";

  try {
    dashboardData = await apiRequest(url, {
      method: id ? "PUT" : "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(payload)
    });
    renderDashboard(dashboardData);
    closeLahanModal();
    showToast(id ? "Lahan berhasil diperbarui." : "Lahan berhasil ditambahkan.");
  } catch (error) {
    showToast(error.message, true);
  }
}

async function deleteLahan(field) {
  if (!window.confirm(`Hapus ${field.nama}?`)) return;
  try {
    dashboardData = await apiRequest(`/api/lahan/${encodeURIComponent(field.id)}`, { method: "DELETE" });
    renderDashboard(dashboardData);
    showToast("Lahan berhasil dihapus.");
  } catch (error) {
    showToast(error.message, true);
  }
}

async function saveParameter(event) {
  event.preventDefault();
  try {
    dashboardData = await apiRequest("/api/parameter", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        targetPanenKg: Number(elements.targetInput.value),
        persenDistribusi: Number(elements.distributionInput.value)
      })
    });
    renderDashboard(dashboardData);
    elements.parameterPanel.hidden = true;
    showToast("Parameter berhasil disimpan.");
  } catch (error) {
    showToast(error.message, true);
  }
}

document.querySelector("#open-add").addEventListener("click", () => openLahanModal());
document.querySelector("#close-modal").addEventListener("click", closeLahanModal);
document.querySelector("#cancel-modal").addEventListener("click", closeLahanModal);
document.querySelector("#toggle-parameter").addEventListener("click", () => {
  elements.parameterPanel.hidden = !elements.parameterPanel.hidden;
});
elements.form.addEventListener("submit", saveLahan);
document.querySelector("#parameter-form").addEventListener("submit", saveParameter);

loadDashboard();
