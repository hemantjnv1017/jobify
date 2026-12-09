// Adds a "Send to Jobify" button to each post in the LinkedIn feed.
// Nothing runs on its own: text is read only from the post whose button you click.
// LinkedIn changes its markup often; if buttons stop appearing, select the post text,
// right-click and use "Send selection to Jobify" instead.

const POST_SELECTORS = [
  "div.feed-shared-update-v2",
  "div[data-urn^='urn:li:activity:']",
  "div[data-id^='urn:li:activity:']",
  "div[data-urn^='urn:li:share:']",
  "[role='article'][data-urn]"
].join(",");

const SEE_MORE_SELECTORS = [
  "button.feed-shared-inline-show-more-text__see-more-less-toggle",
  "button[aria-label*='see more' i]",
  "button[aria-label*='more' i][class*='see-more']"
].join(",");

const MARK = "jobifyButton";

function outermostPost(element) {
  // Posts can nest (reshares); attach one button to the outermost match.
  let current = element;
  let parent = current.parentElement && current.parentElement.closest(POST_SELECTORS);
  while (parent) {
    current = parent;
    parent = current.parentElement && current.parentElement.closest(POST_SELECTORS);
  }
  return current;
}

function postText(post) {
  return post.innerText
    .split("\n")
    .map((line) => line.trim())
    .filter((line) => line && !/^(Like|Comment|Repost|Send|Follow|…more|see more|Reactions?)$/i.test(line))
    .join("\n");
}

async function sendPost(post, button) {
  const seeMore = post.querySelector(SEE_MORE_SELECTORS);
  if (seeMore && seeMore.getAttribute("aria-expanded") !== "true") {
    seeMore.click(); // expand truncated post text before reading it
    await new Promise((resolve) => setTimeout(resolve, 400));
  }
  const text = postText(post);
  if (!text) {
    button.textContent = "No text found";
    return;
  }
  chrome.runtime.sendMessage({ type: "jobify:open", text });
  button.textContent = "Opened in Jobify ✓";
  setTimeout(() => (button.textContent = "Send to Jobify"), 2500);
}

function addButton(post) {
  if (post.dataset[MARK]) {
    return;
  }
  post.dataset[MARK] = "1";
  const button = document.createElement("button");
  button.type = "button";
  button.className = "jobify-send-btn";
  button.textContent = "Send to Jobify";
  button.addEventListener("click", (event) => {
    event.preventDefault();
    event.stopPropagation();
    sendPost(post, button);
  });
  post.prepend(button);
}

// LinkedIn renames its CSS classes often, so we don't depend on them alone.
// Every post has exactly one "Repost" button in its action bar (Like · Comment · Repost · Send).
// Starting from that button, climb up to the largest box that still holds only ONE Repost
// button: that box is the post, and it can never swallow a neighbouring post.
function isRepostButton(button) {
  if (button.classList.contains("jobify-send-btn")) {
    return false;
  }
  const label = `${button.getAttribute("aria-label") || ""} ${button.innerText || ""}`;
  return /\brepost\b/i.test(label);
}

function postsFromActionBars() {
  const repostButtons = Array.from(document.querySelectorAll("button")).filter(isRepostButton);
  const posts = new Set();
  repostButtons.forEach((button) => {
    let best = null;
    let node = button.parentElement;
    while (node && node !== document.body) {
      const inside = repostButtons.filter((other) => node.contains(other)).length;
      if (inside > 1) {
        break; // this box already contains another post
      }
      best = node;
      node = node.parentElement;
    }
    if (best && best !== document.querySelector("main")) {
      posts.add(best);
    }
  });
  return posts;
}

function postsFromSelectors() {
  const posts = new Set();
  document.querySelectorAll(POST_SELECTORS).forEach((element) => posts.add(outermostPost(element)));
  return posts;
}

let lastCount = -1;

function scan() {
  let posts = postsFromSelectors();
  if (posts.size === 0) {
    posts = postsFromActionBars();
  }
  posts.forEach((post) => {
    // Skip a box that sits inside one that already has our button (e.g. a reshared post).
    if (!post.closest("[data-jobify-button]") || post.dataset[MARK]) {
      addButton(post);
    }
  });
  if (posts.size !== lastCount) {
    lastCount = posts.size;
    console.debug(`[Jobify] found ${posts.size} post(s) on this page`);
  }
}

let pending = false;
new MutationObserver(() => {
  if (pending) {
    return;
  }
  pending = true;
  setTimeout(() => {
    pending = false;
    console.debug("[Jobify] content script loaded");
scan();
  }, 500);
}).observe(document.body, { childList: true, subtree: true });

console.debug("[Jobify] content script loaded");
scan();
