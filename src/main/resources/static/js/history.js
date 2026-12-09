const historyBody = document.getElementById("history-body");
const statusEl = document.getElementById("history-status");
const refreshBtn = document.getElementById("refresh-btn");
const dueBanner = document.getElementById("due-banner");

function escapeHtml(value) {
    return String(value)
        .replaceAll("&", "&amp;")
        .replaceAll("<", "&lt;")
        .replaceAll(">", "&gt;")
        .replaceAll('"', "&quot;");
}

function formatDateTime(value) {
    if (!value) {
        return "—";
    }
    const date = new Date(value);
    const sameYear = date.getFullYear() === new Date().getFullYear();
    const day = date.toLocaleDateString(undefined, {
        day: "numeric",
        month: "short",
        ...(sameYear ? {} : { year: "numeric" })
    });
    const time = date.toLocaleTimeString(undefined, { hour: "2-digit", minute: "2-digit" });
    return `${day}, ${time}`;
}

function showStatus(kind, message) {
    statusEl.hidden = false;
    statusEl.className = `status ${kind}`;
    statusEl.textContent = message;
}

function clearStatus() {
    statusEl.hidden = true;
    statusEl.textContent = "";
}

function statusClass(status) {
    return status === "SENT" ? "badge ok" : "badge err";
}

function followUpCell(item) {
    if (item.mailType === "FOLLOW_UP") {
        return `<span class="sub">—</span>`;
    }
    if (item.status !== "SENT") {
        return "—";
    }
    const parts = [];
    if (item.repliedTime) {
        parts.push(`<span class="badge ok">Replied</span>`);
    } else if (item.followUpSent) {
        parts.push(`<span class="sub">Follow-up sent</span>`);
    } else {
        const label = item.followUpDue ? "Send follow-up" : "Follow up early";
        const cls = item.followUpDue ? "small-btn primary" : "small-btn";
        parts.push(`<button type="button" class="${cls}" data-action="follow-up" data-id="${item.id}">${label}</button>`);
    }
    parts.push(item.repliedTime
        ? `<button type="button" class="link-btn" data-action="unreplied" data-id="${item.id}">Undo replied</button>`
        : `<button type="button" class="link-btn" data-action="replied" data-id="${item.id}">They replied</button>`);
    return parts.join(" ");
}

function renderHistory(items) {
    const due = items.filter((item) => item.followUpDue);
    dueBanner.hidden = due.length === 0;
    dueBanner.textContent = due.length === 1
        ? "1 application has had no reply for a few days. A follow-up is due."
        : `${due.length} applications have had no reply for a few days. Follow-ups are due.`;

    if (!items.length) {
        historyBody.innerHTML = `
            <tr class="placeholder-row">
                <td colspan="7">No mail sent yet. <a href="/">Send your first application</a>.</td>
            </tr>
        `;
        return;
    }

    historyBody.innerHTML = items.map((item) => {
        const cc = item.cc?.length
            ? item.cc.map((address) => `<span class="cc-line">${escapeHtml(address)}</span>`).join("")
            : `<span class="sub">—</span>`;
        const error = item.errorMessage
            ? `<span class="error-note" title="${escapeHtml(item.errorMessage)}">${escapeHtml(item.errorMessage)}</span>`
            : "";
        const typeBadge = item.mailType === "FOLLOW_UP" ? `<span class="badge muted">Follow-up</span>` : "";
        return `
            <tr class="${item.followUpDue ? "due-row" : ""}">
                <td class="nowrap">
                    <time datetime="${escapeHtml(item.createdTime || "")}">${formatDateTime(item.createdTime)}</time>
                    ${item.sentTime && formatDateTime(item.sentTime) !== formatDateTime(item.createdTime)
                        ? `<span class="sub">Sent ${formatDateTime(item.sentTime)}</span>` : ""}
                </td>
                <td>
                    <strong>${escapeHtml(item.hrName)}</strong>
                    <span class="sub">${escapeHtml(item.hrEmail)}</span>
                </td>
                <td>${escapeHtml(item.role)}</td>
                <td>${item.company ? escapeHtml(item.company) : `<span class="sub">—</span>`}</td>
                <td>
                    <span class="badges"><span class="${statusClass(item.status)}">${escapeHtml(item.status)}</span>${typeBadge}</span>
                    ${error}
                </td>
                <td>${cc}</td>
                <td class="actions">${followUpCell(item)}</td>
            </tr>
        `;
    }).join("");
}

async function postAction(url, options, successMessage) {
    const response = await fetch(url, options);
    const payload = await response.json().catch(() => ({}));
    if (!response.ok) {
        throw new Error(payload.error || "Something went wrong.");
    }
    showStatus("ok", successMessage);
}

historyBody.addEventListener("click", async (event) => {
    const button = event.target.closest("button[data-action]");
    if (!button) {
        return;
    }
    const id = button.dataset.id;
    const row = button.closest("tr");
    const hr = row.querySelector("strong")?.textContent || "the HR";
    button.disabled = true;
    try {
        if (button.dataset.action === "follow-up") {
            if (!confirm(`Send a follow-up to ${hr} in the same email thread, with your CV attached again?`)) {
                return;
            }
            await postAction(`/api/hr/mail/${id}/follow-up`, { method: "POST" }, `Follow-up sent to ${hr}.`);
        } else {
            const replied = button.dataset.action === "replied";
            await postAction(`/api/hr/mail/${id}/replied`, {
                method: "PUT",
                headers: { "Content-Type": "application/json" },
                body: JSON.stringify({ replied })
            }, replied ? `Marked ${hr} as replied. No follow-up will be suggested.` : `Unmarked ${hr} as replied.`);
        }
        await loadHistory(false);
    } catch (error) {
        showStatus("err", error.message);
    } finally {
        button.disabled = false;
    }
});

async function loadHistory(resetStatus = true) {
    refreshBtn.disabled = true;
    if (resetStatus) {
        clearStatus();
    }

    try {
        const response = await fetch("/api/hr/mail/history");
        const payload = await response.json().catch(() => []);
        if (!response.ok) {
            throw new Error(payload.error || "Could not load mail history.");
        }
        renderHistory(Array.isArray(payload) ? payload : []);
    } catch (error) {
        historyBody.innerHTML = `
            <tr class="placeholder-row">
                <td colspan="7">Could not load history.</td>
            </tr>
        `;
        showStatus("err", error.message);
    } finally {
        refreshBtn.disabled = false;
    }
}

refreshBtn.addEventListener("click", () => loadHistory());
loadHistory();
