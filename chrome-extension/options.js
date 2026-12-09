const DEFAULT_JOBIFY_URL = "http://localhost:8090";
const input = document.getElementById("url");
const saved = document.getElementById("saved");

chrome.storage.sync.get({ jobifyUrl: DEFAULT_JOBIFY_URL }).then(({ jobifyUrl }) => {
  input.value = jobifyUrl;
});

document.getElementById("save").addEventListener("click", async () => {
  const value = input.value.trim() || DEFAULT_JOBIFY_URL;
  try {
    new URL(value);
  } catch {
    input.setCustomValidity("Enter a full URL, e.g. http://localhost:8090");
    input.reportValidity();
    return;
  }
  input.setCustomValidity("");
  await chrome.storage.sync.set({ jobifyUrl: value });
  saved.hidden = false;
  setTimeout(() => (saved.hidden = true), 1500);
});
