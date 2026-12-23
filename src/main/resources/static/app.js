const state = {
    users: [],
    shipments: [],
    activeTab: "client",
    selectedClientId: null,
    selectedCourierId: null,
    courierBatchByTracking: {},
    adminStatusFilter: "ALL",
    activeDraftId: null,
    batchRowCounter: 0
};

document.addEventListener("DOMContentLoaded", () => {
    bindEvents();
    addBatchRow("req-1", "trackingCode", "");
    bootstrapData();
});

function bindEvents() {
    document.querySelectorAll(".tab-btn").forEach((btn) => {
        btn.addEventListener("click", () => switchTab(btn.dataset.tab));
    });

    document.getElementById("btn-refresh-all").addEventListener("click", () => {
        refreshShipments("Dati aggiornati.");
    });

    document.getElementById("feedback-close").addEventListener("click", hideFeedback);

    document.getElementById("client-select").addEventListener("change", (event) => {
        state.selectedClientId = Number(event.target.value) || null;
        state.activeDraftId = null;
        document.getElementById("client-shipment-detail").classList.add("hidden");
        renderClientView();
    });

    document.getElementById("form-create-draft").addEventListener("submit", handleCreateDraft);
    document.getElementById("form-add-parcel").addEventListener("submit", handleAddParcel);
    document.getElementById("btn-confirm-draft").addEventListener("click", handleConfirmDraft);
    document.getElementById("btn-cancel-draft").addEventListener("click", handleCancelDraft);

    document.getElementById("btn-add-batch-row").addEventListener("click", () => {
        state.batchRowCounter += 1;
        addBatchRow(`req-${state.batchRowCounter}`, "trackingCode", "");
    });
    document.getElementById("form-batch-status").addEventListener("submit", handleBatchStatus);

    document.getElementById("courier-select").addEventListener("change", (event) => {
        state.selectedCourierId = Number(event.target.value) || null;
        document.getElementById("courier-shipment-detail").classList.add("hidden");
        loadCourierBatch();
    });
    document.getElementById("btn-load-courier-batch").addEventListener("click", () => {
        loadCourierBatch("Carico corriere aggiornato.");
    });

    document.getElementById("admin-status-filter").addEventListener("change", (event) => {
        state.adminStatusFilter = event.target.value;
        renderAdminView();
    });
    document.getElementById("btn-admin-refresh").addEventListener("click", () => {
        refreshShipments("Elenco spedizioni aggiornato.");
    });
    document.getElementById("form-admin-lookup").addEventListener("submit", handleAdminLookup);
}

async function bootstrapData() {
    try {
        const [users, shipments] = await Promise.all([
            apiRequest("GET", "/api/logistics/users"),
            apiRequest("GET", "/api/logistics/shipments")
        ]);
        state.users = users;
        state.shipments = shipments;
        populateClientSelect();
        populateCourierSelect();
        renderAllViews();
    } catch (err) {
        showFeedback("error", `Errore nel caricamento iniziale: ${err.message}`);
    }
}

async function refreshShipments(successMessage) {
    try {
        state.shipments = await apiRequest("GET", "/api/logistics/shipments");
        if (state.activeTab === "courier" && state.selectedCourierId) {
            await loadCourierBatch(null, true);
        } else {
            renderAllViews();
        }
        if (successMessage) {
            showFeedback("success", successMessage);
        }
    } catch (err) {
        showFeedback("error", err.message);
    }
}

function renderAllViews() {
    renderClientView();
    renderCourierView();
    renderAdminView();
    syncOpenDetailBoxes();
}

async function apiRequest(method, path, body) {
    const options = {
        method,
        headers: {}
    };
    if (body !== undefined) {
        options.headers["Content-Type"] = "application/json";
        options.body = JSON.stringify(body);
    }

    const response = await fetch(path, options);
    let payload = null;
    const text = await response.text();
    if (text) {
        try {
            payload = JSON.parse(text);
        } catch {
            payload = text;
        }
    }

    updateInspector(method, path, response.status, payload);

    if (!response.ok) {
        const message = payload && typeof payload === "object" && payload.error
            ? payload.error
            : `Richiesta fallita (HTTP ${response.status})`;
        throw new Error(message);
    }

    return payload;
}

function updateInspector(method, path, status, payload) {
    const meta = document.getElementById("inspector-meta");
    const body = document.getElementById("inspector-body");
    meta.textContent = `${method} ${path} -> HTTP ${status}`;
    body.textContent = payload === null
        ? "(nessun contenuto)"
        : (typeof payload === "string" ? payload : JSON.stringify(payload, null, 2));
}

function switchTab(tabName) {
    state.activeTab = tabName;
    document.querySelectorAll(".tab-btn").forEach((btn) => {
        btn.classList.toggle("active", btn.dataset.tab === tabName);
    });
    document.querySelectorAll(".tab-panel").forEach((panel) => {
        panel.classList.toggle("hidden", panel.id !== `tab-${tabName}`);
    });
    if (tabName === "courier" && state.selectedCourierId) {
        loadCourierBatch();
    } else if (tabName === "admin") {
        renderAdminView();
    }
}

function populateClientSelect() {
    const select = document.getElementById("client-select");
    const clients = state.users.filter((u) => u.role === "CLIENT");
    select.innerHTML = "";

    if (clients.length === 0) {
        const opt = document.createElement("option");
        opt.value = "";
        opt.textContent = "Nessun utente CLIENT disponibile";
        select.appendChild(opt);
        state.selectedClientId = null;
        return;
    }

    clients.forEach((client) => {
        const opt = document.createElement("option");
        opt.value = String(client.id);
        opt.textContent = `${client.username} (ID ${client.id})`;
        select.appendChild(opt);
    });

    if (!state.selectedClientId || !clients.some((c) => c.id === state.selectedClientId)) {
        state.selectedClientId = clients[0].id;
    }
    select.value = String(state.selectedClientId);
}

function populateCourierSelect() {
    const select = document.getElementById("courier-select");
    const couriers = state.users.filter((u) => u.role === "COURIER");
    select.innerHTML = "";

    if (couriers.length === 0) {
        const opt = document.createElement("option");
        opt.value = "";
        opt.textContent = "Nessun utente COURIER disponibile";
        select.appendChild(opt);
        state.selectedCourierId = null;
        return;
    }

    couriers.forEach((courier) => {
        const opt = document.createElement("option");
        opt.value = String(courier.id);
        opt.textContent = `${courier.username} (ID ${courier.id})`;
        select.appendChild(opt);
    });

    if (!state.selectedCourierId || !couriers.some((c) => c.id === state.selectedCourierId)) {
        state.selectedCourierId = couriers[0].id;
    }
    select.value = String(state.selectedCourierId);
}

function renderClientView() {
    renderActiveDraft();
    renderClientShipments();
}

function renderActiveDraft() {
    const emptyEl = document.getElementById("active-draft-empty");
    const panelEl = document.getElementById("active-draft-panel");

    const draft = state.shipments.find(
        (s) => s.id === state.activeDraftId && s.status === "DRAFT"
    );

    if (!draft) {
        state.activeDraftId = null;
        emptyEl.classList.remove("hidden");
        panelEl.classList.add("hidden");
        return;
    }

    emptyEl.classList.add("hidden");
    panelEl.classList.remove("hidden");

    document.getElementById("active-draft-id").textContent = String(draft.id);
    document.getElementById("active-draft-tracking").textContent = draft.trackingCode;
    document.getElementById("active-draft-badges").innerHTML =
        `${statusBadge(draft.status)} ${priorityBadge(draft.priority)} <span class="badge badge-standard">${escapeHtml(draft.destinationZone)}</span>`;

    const tbody = document.getElementById("active-draft-parcels");
    if (!draft.parcels || draft.parcels.length === 0) {
        tbody.innerHTML = `<tr><td colspan="5" class="empty-state">Nessun pacco presente. Aggiungi almeno un pacco prima di confermare.</td></tr>`;
        return;
    }

    tbody.innerHTML = draft.parcels.map((parcel) => `
        <tr>
            <td>${parcel.id}</td>
            <td>${escapeHtml(String(parcel.weightKg))}</td>
            <td>${escapeHtml(parcel.dimensions)}</td>
            <td>${escapeHtml(parcel.description || "-")}</td>
            <td>
                <button type="button" class="btn btn-danger btn-sm" data-remove-parcel="${parcel.id}">
                    Rimuovi
                </button>
            </td>
        </tr>
    `).join("");

    tbody.querySelectorAll("[data-remove-parcel]").forEach((btn) => {
        btn.addEventListener("click", () => handleRemoveParcel(Number(btn.dataset.removeParcel)));
    });
}

function renderClientShipments() {
    const tbody = document.getElementById("client-shipments-body");
    const mine = state.shipments.filter((s) => s.clientId === state.selectedClientId);

    if (mine.length === 0) {
        tbody.innerHTML = `<tr><td colspan="8" class="empty-state">Nessuna spedizione trovata per il cliente selezionato.</td></tr>`;
        return;
    }

    tbody.innerHTML = mine.map((s) => `
        <tr>
            <td>${s.id}</td>
            <td><code>${escapeHtml(s.trackingCode)}</code></td>
            <td>${escapeHtml(s.destinationZone)}</td>
            <td>${priorityBadge(s.priority)}</td>
            <td>${statusBadge(s.status)}</td>
            <td>${s.parcels ? s.parcels.length : 0}</td>
            <td>${escapeHtml(formatUsername(s.courierId))}</td>
            <td>
                <div class="actions">
                    ${s.status === "DRAFT"
                        ? `<button type="button" class="btn btn-secondary btn-sm" data-open-draft="${s.id}">Modifica bozza</button>`
                        : ""}
                    <button type="button" class="btn btn-secondary btn-sm" data-inspect-shipment="${s.id}">Dettagli</button>
                </div>
            </td>
        </tr>
    `).join("");

    tbody.querySelectorAll("[data-open-draft]").forEach((btn) => {
        btn.addEventListener("click", () => {
            state.activeDraftId = Number(btn.dataset.openDraft);
            renderActiveDraft();
            showFeedback("success", `Bozza #${state.activeDraftId} caricata nell'editor.`);
        });
    });

    tbody.querySelectorAll("[data-inspect-shipment]").forEach((btn) => {
        btn.addEventListener("click", () => handleInspectClientShipment(Number(btn.dataset.inspectShipment)));
    });
}

async function handleCreateDraft(event) {
    event.preventDefault();
    if (!state.selectedClientId) {
        showFeedback("error", "Seleziona un cliente valido prima di creare una bozza.");
        return;
    }

    const destinationZone = document.getElementById("draft-zone").value;
    const priority = document.getElementById("draft-priority").value;
    const weightRaw = document.getElementById("init-weight").value.trim();
    const dimensions = document.getElementById("init-dimensions").value.trim();
    const description = document.getElementById("init-description").value.trim();

    const parcels = [];
    if (weightRaw || dimensions || description) {
        if (!weightRaw || !dimensions) {
            showFeedback("error", "Per includere il pacco iniziale inserisci sia peso che dimensioni.");
            return;
        }
        parcels.push({
            weightKg: Number(weightRaw),
            dimensions,
            description
        });
    }

    try {
        const created = await apiRequest("POST", "/api/logistics/shipments/draft", {
            clientId: state.selectedClientId,
            destinationZone,
            priority,
            parcels
        });
        state.activeDraftId = created.id;
        event.target.reset();
        await refreshShipments(`Bozza #${created.id} (${created.trackingCode}) creata.`);
    } catch (err) {
        showFeedback("error", err.message);
    }
}

async function handleAddParcel(event) {
    event.preventDefault();
    if (!state.activeDraftId) {
        return;
    }

    const weightKg = Number(document.getElementById("parcel-weight").value);
    const dimensions = document.getElementById("parcel-dimensions").value.trim();
    const description = document.getElementById("parcel-description").value.trim();

    try {
        await apiRequest("POST", `/api/logistics/shipments/${state.activeDraftId}/parcels`, {
            weightKg,
            dimensions,
            description
        });
        event.target.reset();
        await refreshShipments(`Pacco aggiunto alla bozza #${state.activeDraftId}.`);
    } catch (err) {
        showFeedback("error", err.message);
    }
}

async function handleRemoveParcel(parcelId) {
    if (!state.activeDraftId) {
        return;
    }

    try {
        await apiRequest("DELETE", `/api/logistics/shipments/${state.activeDraftId}/parcels/${parcelId}`);
        await refreshShipments(`Pacco #${parcelId} rimosso dalla bozza #${state.activeDraftId}.`);
    } catch (err) {
        showFeedback("error", err.message);
    }
}

async function handleConfirmDraft() {
    if (!state.activeDraftId) {
        return;
    }

    const draftId = state.activeDraftId;
    try {
        const confirmed = await apiRequest("POST", `/api/logistics/shipments/${draftId}/confirm`);
        state.activeDraftId = null;
        await refreshShipments(`Spedizione #${confirmed.id} (${confirmed.trackingCode}) confermata.`);
    } catch (err) {
        showFeedback("error", err.message);
    }
}

async function handleCancelDraft() {
    if (!state.activeDraftId) {
        return;
    }

    const draftId = state.activeDraftId;
    try {
        await apiRequest("DELETE", `/api/logistics/shipments/${draftId}`);
        state.activeDraftId = null;
        await refreshShipments(`Bozza #${draftId} annullata.`);
    } catch (err) {
        showFeedback("error", err.message);
    }
}

async function handleInspectClientShipment(shipmentId) {
    await inspectShipmentInto(shipmentId, "client-shipment-detail");
}

async function inspectShipmentInto(shipmentId, targetElementId) {
    const box = document.getElementById(targetElementId);
    try {
        const s = await apiRequest("GET", `/api/logistics/shipments/${shipmentId}`);
        renderShipmentDetailBox(box, s);
    } catch (err) {
        delete box.dataset.shipmentId;
        box.classList.add("hidden");
        showFeedback("error", err.message);
    }
}

function renderShipmentDetailBox(box, s) {
    const parcelsHtml = s.parcels && s.parcels.length > 0
        ? `<ul>${s.parcels.map((p) => `<li>#${p.id} &mdash; ${escapeHtml(String(p.weightKg))} kg, ${escapeHtml(p.dimensions)} (${escapeHtml(p.description || "senza descrizione")})</li>`).join("")}</ul>`
        : `<p class="empty-state">Nessun pacco registrato.</p>`;

    box.dataset.shipmentId = String(s.id);
    box.innerHTML = `
        <div class="meta-bar">
            <strong>Dettaglio spedizione #${s.id} &mdash; <code>${escapeHtml(s.trackingCode)}</code></strong>
            <div class="inline-badges">${statusBadge(s.status)} ${priorityBadge(s.priority)}</div>
        </div>
        <p>
            Cliente: <strong>${escapeHtml(formatUsername(s.clientId))}</strong> &middot;
            Corriere: <strong>${escapeHtml(formatUsername(s.courierId))}</strong> &middot;
            Zona: <strong>${escapeHtml(s.destinationZone)}</strong> &middot;
            Retry: <strong>${s.retryCount}</strong>
        </p>
        <p class="muted-text">
            Creata: ${escapeHtml(formatTimestamp(s.createdAt))} &middot;
            Consegnata: ${escapeHtml(formatTimestamp(s.deliveredAt))}
        </p>
        <div><strong>Pacchi (${s.parcels ? s.parcels.length : 0}):</strong>${parcelsHtml}</div>
    `;
    box.classList.remove("hidden");
}

function syncOpenDetailBoxes() {
    ["client-shipment-detail", "courier-shipment-detail", "admin-shipment-detail"].forEach((id) => {
        const box = document.getElementById(id);
        if (!box || box.classList.contains("hidden") || !box.dataset.shipmentId) {
            return;
        }
        const shipmentId = Number(box.dataset.shipmentId);
        const updated = state.shipments.find((s) => s.id === shipmentId);
        if (updated) {
            renderShipmentDetailBox(box, updated);
        } else {
            delete box.dataset.shipmentId;
            box.classList.add("hidden");
        }
    });
}

async function loadCourierBatch(successMessage, skipShipmentsReload = false) {
    if (!state.selectedCourierId) {
        state.courierBatchByTracking = {};
        renderCourierView();
        return;
    }

    try {
        if (!skipShipmentsReload) {
            state.shipments = await apiRequest("GET", "/api/logistics/shipments");
        }
        const batchResult = await apiRequest("POST", "/api/logistics/shipments/batch-status", {
            requests: [
                {
                    requestId: `courier-${state.selectedCourierId}`,
                    trackingCode: null,
                    courierId: state.selectedCourierId
                }
            ]
        });

        const map = {};
        const first = (batchResult.responses || [])[0];
        if (first && first.shipments) {
            first.shipments.forEach((item) => {
                map[item.trackingCode] = item;
            });
        }
        state.courierBatchByTracking = map;
        renderAllViews();
        if (successMessage) {
            showFeedback("success", successMessage);
        }
    } catch (err) {
        showFeedback("error", err.message);
    }
}

function renderCourierView() {
    const tbody = document.getElementById("courier-shipments-body");
    if (!state.selectedCourierId) {
        tbody.innerHTML = `<tr><td colspan="9" class="empty-state">Nessun corriere selezionato.</td></tr>`;
        return;
    }

    const assigned = state.shipments.filter((s) => s.courierId === state.selectedCourierId);
    if (assigned.length === 0) {
        tbody.innerHTML = `<tr><td colspan="9" class="empty-state">Nessuna spedizione assegnata a questo corriere.</td></tr>`;
        return;
    }

    tbody.innerHTML = assigned.map((s) => {
        const batchInfo = state.courierBatchByTracking[s.trackingCode];
        const etaText = batchInfo ? `${batchInfo.estimatedDeliveryHours}h` : "-";

        let actionButtons = `<span class="muted-text">Nessuna azione</span>`;
        if (s.status === "CONFIRMED") {
            actionButtons = `<button type="button" class="btn btn-primary btn-sm" data-status-id="${s.id}" data-target-status="IN_TRANSIT">Avvia (IN_TRANSIT)</button>`;
        } else if (s.status === "IN_TRANSIT") {
            actionButtons = `
                <button type="button" class="btn btn-primary btn-sm" data-status-id="${s.id}" data-target-status="DELIVERED">Consegnata</button>
                <button type="button" class="btn btn-danger btn-sm" data-status-id="${s.id}" data-target-status="FAILED">Fallita</button>
            `;
        } else if (s.status === "FAILED") {
            actionButtons = `<button type="button" class="btn btn-secondary btn-sm" data-status-id="${s.id}" data-target-status="IN_TRANSIT">Riprova (IN_TRANSIT)</button>`;
        } else if (s.status === "DELIVERED") {
            actionButtons = `<span class="muted-text">Completata</span>`;
        }

        return `
            <tr>
                <td>${s.id}</td>
                <td><code>${escapeHtml(s.trackingCode)}</code></td>
                <td>${escapeHtml(s.destinationZone)}</td>
                <td>${priorityBadge(s.priority)}</td>
                <td>${statusBadge(s.status)}</td>
                <td>${escapeHtml(etaText)}</td>
                <td>${s.parcels ? s.parcels.length : 0}</td>
                <td>${s.retryCount}</td>
                <td>
                    <div class="actions">
                        ${actionButtons}
                        <button type="button" class="btn btn-secondary btn-sm" data-courier-inspect="${s.id}">Dettagli</button>
                    </div>
                </td>
            </tr>
        `;
    }).join("");

    tbody.querySelectorAll("[data-status-id]").forEach((btn) => {
        btn.addEventListener("click", () => {
            handleUpdateStatus(Number(btn.dataset.statusId), btn.dataset.targetStatus);
        });
    });

    tbody.querySelectorAll("[data-courier-inspect]").forEach((btn) => {
        btn.addEventListener("click", () => {
            inspectShipmentInto(Number(btn.dataset.courierInspect), "courier-shipment-detail");
        });
    });
}

async function handleUpdateStatus(shipmentId, targetStatus) {
    try {
        const updated = await apiRequest("PUT", `/api/logistics/shipments/${shipmentId}/status`, {
            status: targetStatus
        });
        await refreshShipments(`Spedizione #${updated.id} aggiornata a ${updated.status}.`);
    } catch (err) {
        showFeedback("error", err.message);
    }
}

function renderAdminView() {
    const tbody = document.getElementById("admin-shipments-body");
    const couriers = state.users.filter((u) => u.role === "COURIER");
    const filtered = state.adminStatusFilter === "ALL"
        ? state.shipments
        : state.shipments.filter((s) => s.status === state.adminStatusFilter);

    if (filtered.length === 0) {
        tbody.innerHTML = `<tr><td colspan="10" class="empty-state">Nessuna spedizione trovata con il filtro selezionato.</td></tr>`;
        return;
    }

    tbody.innerHTML = filtered.map((s) => {
        let courierCell;
        if (s.status === "CONFIRMED" && couriers.length > 0) {
            const options = couriers.map((c) => `
                <option value="${c.id}" ${s.courierId === c.id ? "selected" : ""}>
                    ${escapeHtml(c.username)} (#${c.id})
                </option>
            `).join("");
            courierCell = `
                <div class="assign-inline">
                    <select data-assign-select="${s.id}">${options}</select>
                    <button type="button" class="btn btn-primary btn-sm" data-assign-btn="${s.id}">Assegna</button>
                </div>
            `;
        } else {
            courierCell = escapeHtml(formatUsername(s.courierId));
        }

        return `
            <tr>
                <td>${s.id}</td>
                <td><code>${escapeHtml(s.trackingCode)}</code></td>
                <td>${escapeHtml(formatUsername(s.clientId))}</td>
                <td>${escapeHtml(s.destinationZone)}</td>
                <td>${priorityBadge(s.priority)}</td>
                <td>${statusBadge(s.status)}</td>
                <td>${s.parcels ? s.parcels.length : 0}</td>
                <td>${s.retryCount}</td>
                <td>${courierCell}</td>
                <td>
                    <button type="button" class="btn btn-secondary btn-sm" data-admin-inspect="${s.id}">Dettagli</button>
                </td>
            </tr>
        `;
    }).join("");

    tbody.querySelectorAll("[data-assign-btn]").forEach((btn) => {
        btn.addEventListener("click", () => {
            const shipmentId = Number(btn.dataset.assignBtn);
            const select = tbody.querySelector(`[data-assign-select="${shipmentId}"]`);
            if (select) {
                handleAssignCourier(shipmentId, Number(select.value));
            }
        });
    });

    tbody.querySelectorAll("[data-admin-inspect]").forEach((btn) => {
        btn.addEventListener("click", () => {
            const shipmentId = Number(btn.dataset.adminInspect);
            document.getElementById("admin-lookup-id").value = String(shipmentId);
            inspectShipmentInto(shipmentId, "admin-shipment-detail");
        });
    });
}

async function handleAssignCourier(shipmentId, courierId) {
    try {
        const updated = await apiRequest("PUT", `/api/logistics/shipments/${shipmentId}/assign`, {
            courierId
        });
        await refreshShipments(
            `Spedizione #${updated.id} assegnata a ${formatUsername(updated.courierId)}.`
        );
    } catch (err) {
        showFeedback("error", err.message);
    }
}

async function handleAdminLookup(event) {
    event.preventDefault();
    const id = Number(document.getElementById("admin-lookup-id").value);
    if (!id) {
        return;
    }
    await inspectShipmentInto(id, "admin-shipment-detail");
}

function addBatchRow(requestId, mode, value) {
    if (state.batchRowCounter === 0) {
        state.batchRowCounter = 1;
    }
    const container = document.getElementById("batch-rows");
    const row = document.createElement("div");
    row.className = "batch-row";
    row.innerHTML = `
        <input type="text" class="batch-req-id" value="${escapeHtml(requestId)}" placeholder="requestId" required>
        <select class="batch-mode">
            <option value="trackingCode" ${mode === "trackingCode" ? "selected" : ""}>Tracking Code</option>
            <option value="courierId" ${mode === "courierId" ? "selected" : ""}>Courier ID</option>
        </select>
        <input type="text" class="batch-value" value="${escapeHtml(value)}" placeholder="es. TRK-12345678 oppure ID corriere">
        <button type="button" class="btn btn-danger btn-sm batch-remove">Rimuovi</button>
    `;
    row.querySelector(".batch-remove").addEventListener("click", () => {
        if (container.children.length > 1) {
            row.remove();
        }
    });
    container.appendChild(row);
}

async function handleBatchStatus(event) {
    event.preventDefault();
    const rows = Array.from(document.querySelectorAll("#batch-rows .batch-row"));
    const requests = rows.map((row) => {
        const requestId = row.querySelector(".batch-req-id").value.trim();
        const mode = row.querySelector(".batch-mode").value;
        const rawValue = row.querySelector(".batch-value").value.trim();
        return {
            requestId,
            trackingCode: mode === "trackingCode" && rawValue ? rawValue : null,
            courierId: mode === "courierId" && rawValue ? Number(rawValue) : null
        };
    });

    try {
        const result = await apiRequest("POST", "/api/logistics/shipments/batch-status", { requests });
        renderBatchResults(result.responses || []);
        showFeedback("success", `Batch eseguito: ${(result.responses || []).length} risposte ricevute.`);
    } catch (err) {
        showFeedback("error", err.message);
    }
}

function renderBatchResults(responses) {
    const wrap = document.getElementById("batch-results-wrap");
    const tbody = document.getElementById("batch-results-body");
    wrap.classList.remove("hidden");

    tbody.innerHTML = responses.map((item) => {
        const statusHtml = item.found
            ? `<span class="badge badge-delivered">OK</span>`
            : `<span class="badge badge-failed">NON TROVATO / ERRORE</span>`;

        let detailHtml;
        if (item.error) {
            detailHtml = `<span>${escapeHtml(item.error)}</span>`;
        } else if (!item.shipments || item.shipments.length === 0) {
            detailHtml = `<span class="empty-state">Nessuna spedizione trovata.</span>`;
        } else {
            detailHtml = item.shipments.map((s) => `
                <div>
                    <code>${escapeHtml(s.trackingCode)}</code>
                    ${statusBadge(s.status)}
                    ${priorityBadge(s.priority)}
                    &middot; Zona ${escapeHtml(s.destinationZone)}
                    &middot; Stima: <strong>${s.estimatedDeliveryHours}h</strong>
                    &middot; Retry: ${s.retryCount}
                </div>
            `).join("");
        }

        return `
            <tr>
                <td><code>${escapeHtml(item.requestId)}</code></td>
                <td>${statusHtml}</td>
                <td>${detailHtml}</td>
            </tr>
        `;
    }).join("");
}

function formatUsername(userId) {
    if (userId === null || userId === undefined) {
        return "-";
    }
    const user = state.users.find((u) => u.id === userId);
    return user ? `${user.username} (#${user.id})` : `ID #${userId}`;
}

function formatTimestamp(isoValue) {
    if (!isoValue) {
        return "-";
    }
    return String(isoValue).replace("T", " ").slice(0, 19);
}

function statusBadge(status) {
    const cls = `badge-${String(status).toLowerCase()}`;
    return `<span class="badge ${cls}">${escapeHtml(status)}</span>`;
}

function priorityBadge(priority) {
    const cls = `badge-${String(priority).toLowerCase()}`;
    return `<span class="badge ${cls}">${escapeHtml(priority)}</span>`;
}

function showFeedback(type, message) {
    const banner = document.getElementById("feedback-banner");
    const msgEl = document.getElementById("feedback-message");
    banner.className = `banner ${type}`;
    msgEl.textContent = message;
}

function hideFeedback() {
    document.getElementById("feedback-banner").classList.add("hidden");
}

function escapeHtml(value) {
    return String(value)
        .replace(/&/g, "&amp;")
        .replace(/</g, "&lt;")
        .replace(/>/g, "&gt;")
        .replace(/"/g, "&quot;")
        .replace(/'/g, "&#39;");
}
