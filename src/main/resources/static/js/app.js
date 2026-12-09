const form = document.getElementById("mail-form");
const hrName = document.getElementById("hrName");
const email = document.getElementById("email");
const role = document.getElementById("role");
const company = document.getElementById("company");
const subject = document.getElementById("subject");
const fitParagraph = document.getElementById("fitParagraph");
const fitCount = document.getElementById("fit-count");
const ccInput = document.getElementById("cc-input");
const ccAdd = document.getElementById("cc-add");
const ccList = document.getElementById("cc-list");
const statusEl = document.getElementById("form-status");
const sendBtn = document.getElementById("send-btn");

const postAsks = document.getElementById("post-asks");
const postAsksList = document.getElementById("post-asks-list");
const skillsRow = document.getElementById("skills-row");
const skillsList = document.getElementById("skills-list");

const previewSubject = document.getElementById("preview-subject");
const previewFrame = document.getElementById("preview-frame");

const postText = document.getElementById("post-text");
const extractBtn = document.getElementById("extract-btn");
const clearPost = document.getElementById("clear-post");
const warningsEl = document.getElementById("extract-warnings");
const sourceEl = document.getElementById("extract-source");

const cc = [];
// True once the form was filled from a LinkedIn post: the mail then mentions the post.
let fromLinkedInPost = false;

// ---------- CC ----------

function renderCc() {
    ccList.hidden = cc.length === 0;
    ccList.innerHTML = "";
    cc.forEach((address, index) => {
        const item = document.createElement("li");
        item.textContent = address;
        const remove = document.createElement("button");
        remove.type = "button";
        remove.setAttribute("aria-label", `Remove ${address}`);
        remove.textContent = "×";
        remove.addEventListener("click", () => {
            cc.splice(index, 1);
            renderCc();
        });
        item.appendChild(remove);
        ccList.appendChild(item);
    });
}

function addCc() {
    const address = ccInput.value.trim();
    if (!address) {
        return;
    }
    if (!ccInput.checkValidity()) {
        ccInput.reportValidity();
        return;
    }
    if (!cc.includes(address)) {
        cc.push(address);
        renderCc();
    }
    ccInput.value = "";
    ccInput.focus();
}

ccAdd.addEventListener("click", addCc);
ccInput.addEventListener("keydown", (event) => {
    if (event.key === "Enter") {
        event.preventDefault();
        addCc();
    }
});

// ---------- Preview ----------

function mailFields() {
    return {
        hrName: hrName.value.trim(),
        role: role.value.trim(),
        company: company.value.trim(),
        fitParagraph: fitParagraph.value.trim(),
        subject: subject.value.trim(),
        fromLinkedInPost
    };
}

let previewTimer = null;
let previewSeq = 0;

function schedulePreview() {
    clearTimeout(previewTimer);
    previewTimer = setTimeout(renderPreview, 350);
}

async function renderPreview() {
    const seq = ++previewSeq;
    try {
        const response = await fetch("/api/hr/mail/preview", {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify(mailFields())
        });
        const payload = await response.json().catch(() => ({}));
        if (seq !== previewSeq) {
            return; // a newer preview is on its way
        }
        if (!response.ok) {
            previewSubject.textContent = payload.error || "Preview unavailable";
            return;
        }
        previewSubject.textContent = payload.subject;
        subject.placeholder = payload.subject;
        previewFrame.srcdoc = payload.html;
    } catch {
        if (seq === previewSeq) {
            previewSubject.textContent = "Preview unavailable (is the server running?)";
        }
    }
}

previewFrame.addEventListener("load", () => {
    const doc = previewFrame.contentDocument;
    if (doc && doc.body) {
        previewFrame.style.height = `${doc.documentElement.scrollHeight + 8}px`;
    }
});

function updateFitCount() {
    fitCount.textContent = String(fitParagraph.value.length);
}

[hrName, role, company, subject, fitParagraph].forEach((input) => {
    input.addEventListener("input", schedulePreview);
});
fitParagraph.addEventListener("input", updateFitCount);

// ---------- Send ----------

function showStatus(kind, message) {
    statusEl.hidden = false;
    statusEl.className = `status ${kind}`;
    statusEl.textContent = message;
}

form.addEventListener("submit", async (event) => {
    event.preventDefault();
    if (!form.checkValidity()) {
        form.reportValidity();
        return;
    }

    sendBtn.disabled = true;
    showStatus("ok", "Sending…");

    try {
        const response = await fetch("/api/hr/mail", {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({ email: email.value.trim(), cc, ...mailFields() })
        });
        const payload = await response.json().catch(() => ({}));
        if (!response.ok) {
            throw new Error(payload.error || "Could not send mail.");
        }
        showStatus("ok", `Sent to ${payload.to}${cc.length ? ` (CC: ${cc.join(", ")})` : ""}.`);
    } catch (error) {
        showStatus("err", error.message);
    } finally {
        sendBtn.disabled = false;
    }
});

// ---------- From a LinkedIn post ----------

function showWarnings(warnings) {
    warningsEl.innerHTML = "";
    warningsEl.hidden = warnings.length === 0;
    warnings.forEach((text) => {
        const item = document.createElement("li");
        item.textContent = text;
        warningsEl.appendChild(item);
    });
}

function showPostDetails(instructions, skills) {
    postAsksList.innerHTML = "";
    instructions.forEach((text) => {
        const item = document.createElement("li");
        item.textContent = text;
        postAsksList.appendChild(item);
    });
    postAsks.hidden = instructions.length === 0;

    skillsList.textContent = skills.join(", ");
    skillsRow.hidden = skills.length === 0;
}

async function extractPost() {
    const text = postText.value.trim();
    if (!text) {
        showWarnings(["Paste a LinkedIn post first."]);
        postText.focus();
        return;
    }
    extractBtn.disabled = true;
    sourceEl.hidden = false;
    sourceEl.textContent = "Reading post…";
    try {
        const response = await fetch("/api/linkedin/extract", {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({ text })
        });
        const payload = await response.json().catch(() => ({}));
        if (!response.ok) {
            throw new Error(payload.error || "Could not read the post.");
        }
        email.value = payload.hrEmail || "";
        hrName.value = payload.hrName || "";
        role.value = payload.role || "";
        company.value = payload.company || "";
        subject.value = payload.suggestedSubject || "";
        fitParagraph.value = payload.fitParagraph || "";
        updateFitCount();
        cc.length = 0;
        (payload.otherEmails || []).forEach((address) => cc.push(address));
        renderCc();
        fromLinkedInPost = true;

        showPostDetails(payload.instructions || [], payload.requiredSkills || []);
        statusEl.hidden = true;
        showWarnings(payload.warnings || []);
        sourceEl.textContent = payload.source === "claude" ? "Filled by AI" : "Filled by rules";
        renderPreview();

        const firstEmpty = [email, hrName, role].find((input) => !input.value);
        (firstEmpty || fitParagraph).focus();
    } catch (error) {
        sourceEl.hidden = true;
        showWarnings([error.message]);
    } finally {
        extractBtn.disabled = false;
    }
}

extractBtn.addEventListener("click", extractPost);

clearPost.addEventListener("click", () => {
    postText.value = "";
    sourceEl.hidden = true;
    fromLinkedInPost = false;
    showWarnings([]);
    showPostDetails([], []);
    schedulePreview();
    postText.focus();
});

// The Chrome extension opens /#post=<url-encoded post text>. The fragment never reaches the server.
function loadPostFromHash() {
    const match = location.hash.match(/^#post=(.*)$/s);
    if (!match) {
        return;
    }
    let text = "";
    try {
        text = decodeURIComponent(match[1]);
    } catch {
        return;
    }
    history.replaceState(null, "", location.pathname + location.search);
    postText.value = text;
    extractPost();
}

window.addEventListener("hashchange", loadPostFromHash);

async function showCvName() {
    try {
        const response = await fetch("/api/profile");
        if (response.ok) {
            const profile = await response.json();
            if (profile.cvFileName) {
                document.getElementById("cv-name").textContent = ` as ${profile.cvFileName}`;
            }
        }
    } catch {
        // the preview already reports server problems
    }
}

renderCc();
updateFitCount();
renderPreview();
showCvName();
loadPostFromHash();
