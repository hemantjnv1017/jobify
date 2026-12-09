// Opens the Jobify compose page with the post text in the URL fragment (#post=...).
// The fragment stays in the browser; Jobify's page reads it and calls its own /api/linkedin/extract.

const DEFAULT_JOBIFY_URL = "http://localhost:8090";
const MAX_CHARS = 20000; // matches the server-side limit

async function jobifyUrl() {
  const { jobifyUrl } = await chrome.storage.sync.get({ jobifyUrl: DEFAULT_JOBIFY_URL });
  return jobifyUrl.replace(/\/+$/, "");
}

async function openInJobify(text) {
  const clean = (text || "").trim().slice(0, MAX_CHARS);
  if (!clean) {
    return;
  }
  const base = await jobifyUrl();
  await chrome.tabs.create({ url: `${base}/#post=${encodeURIComponent(clean)}` });
}

chrome.runtime.onInstalled.addListener(() => {
  chrome.contextMenus.create({
    id: "jobify-send-selection",
    title: "Send selection to Jobify",
    contexts: ["selection"]
  });
});

chrome.contextMenus.onClicked.addListener((info) => {
  if (info.menuItemId === "jobify-send-selection") {
    openInJobify(info.selectionText);
  }
});

chrome.runtime.onMessage.addListener((message) => {
  if (message && message.type === "jobify:open" && typeof message.text === "string") {
    openInJobify(message.text);
  }
});
