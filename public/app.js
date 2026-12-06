const STORAGE_KEY = "gnims-campus-board-notices-v1";
const ATTACHMENT_DB = "gnims-campus-board-attachments-v1";
const MAX_ATTACHMENT_BYTES = 4 * 1024 * 1024;
const ALLOWED_ATTACHMENT_TYPES = ["image/png", "image/jpeg", "image/webp", "application/pdf"];

const initialNotices = [
  {
    id: "exam-timetable",
    title: "End-semester examination timetable",
    category: "Exams",
    priority: "Urgent",
    description: "The end-semester timetable is available from your department office. Please check your subject, date and reporting time.",
    author: "Prof. Ifrah Kampoo",
    posted: "Today",
    expiry: "20 Dec"
  },
  {
    id: "case-study",
    title: "Management case study presentations",
    category: "Academics",
    priority: "Normal",
    description: "Final-year groups should submit their presentation decks to the course coordinator by Friday. Presentation slots will be shared in class.",
    author: "Prof. Mansi Mehta",
    posted: "Yesterday",
    expiry: "15 Dec"
  },
  {
    id: "winter-social",
    title: "GNIMS Winter Social",
    category: "Events",
    priority: "Normal",
    description: "Join friends for an evening of music, food and activities. Open to students and faculty.",
    author: "Student Council",
    posted: "2 days ago",
    expiry: "18 Dec"
  },
  {
    id: "placement-workshop",
    title: "Resume and interview preparation workshop",
    category: "Placements",
    priority: "Normal",
    description: "The placement cell is hosting a practical session on interview preparation. Contact your class coordinator for registration details.",
    author: "GNIMS Placement Cell",
    posted: "3 days ago",
    expiry: "19 Dec"
  }
];

const loginScreen = document.querySelector("#login-screen");
const portalScreen = document.querySelector("#portal-screen");
const loginForm = document.querySelector("#login-form");
const passwordDialog = document.querySelector("#password-dialog");
const loginError = document.querySelector("#login-error");
const noticeList = document.querySelector("#notice-list");
const searchInput = document.querySelector("#notice-search");
const emptyState = document.querySelector("#empty-state");
const postForm = document.querySelector("#post-form");
const toast = document.querySelector("#toast");
const roleButtons = [...document.querySelectorAll(".role-option")];
const filterButtons = [...document.querySelectorAll(".filter-button")];
let currentRole = "STUDENT";
let currentUser = "";
let selectedFilter = "All";
let toastTimeout;
let noticeRenderId = 0;

document.querySelector("#forgot-password").addEventListener("click", () => passwordDialog.showModal());

function showToast(message) {
  toast.textContent = message;
  toast.classList.add("is-visible");
  clearTimeout(toastTimeout);
  toastTimeout = setTimeout(() => toast.classList.remove("is-visible"), 2600);
}

function readNotices() {
  const saved = localStorage.getItem(STORAGE_KEY);
  if (!saved) return [...initialNotices];
  try {
    const parsed = JSON.parse(saved);
    if (!Array.isArray(parsed)) throw new TypeError("Saved notices are not a list.");
    return parsed;
  } catch (error) {
    console.error("Could not read saved notices; displaying the sample notices instead.", error);
    showToast("Saved notice data could not be read. Showing sample notices.");
    return [...initialNotices];
  }
}

let notices = readNotices();

function saveNotices() {
  try {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(notices));
    return true;
  } catch (error) {
    console.error("Could not save notices in this browser.", error);
    showToast("Couldn't save changes in this browser. They may be lost when you leave.");
    return false;
  }
}

function escapeHtml(value) {
  return String(value).replace(/[&<>"']/g, character => ({
    "&": "&amp;",
    "<": "&lt;",
    ">": "&gt;",
    '"': "&quot;",
    "'": "&#39;"
  })[character]);
}

function openAttachmentDatabase() {
  return new Promise((resolve, reject) => {
    const request = indexedDB.open(ATTACHMENT_DB, 1);
    request.onupgradeneeded = () => {
      if (!request.result.objectStoreNames.contains("attachments")) {
        request.result.createObjectStore("attachments", { keyPath: "id" });
      }
    };
    request.onsuccess = () => resolve(request.result);
    request.onerror = () => reject(request.error);
  });
}

async function saveAttachment(id, file) {
  const dataUrl = await new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => resolve(reader.result);
    reader.onerror = () => reject(reader.error);
    reader.readAsDataURL(file);
  });
  const database = await openAttachmentDatabase();
  await new Promise((resolve, reject) => {
    const transaction = database.transaction("attachments", "readwrite");
    transaction.objectStore("attachments").put({ id, name: file.name, type: file.type, dataUrl });
    transaction.oncomplete = resolve;
    transaction.onerror = () => reject(transaction.error);
    transaction.onabort = () => reject(transaction.error);
  });
}

async function getAttachment(id) {
  const database = await openAttachmentDatabase();
  return new Promise((resolve, reject) => {
    const request = database.transaction("attachments", "readonly").objectStore("attachments").get(id);
    request.onsuccess = () => resolve(request.result || null);
    request.onerror = () => reject(request.error);
  });
}

async function removeAttachment(id) {
  const database = await openAttachmentDatabase();
  await new Promise((resolve, reject) => {
    const transaction = database.transaction("attachments", "readwrite");
    transaction.objectStore("attachments").delete(id);
    transaction.oncomplete = resolve;
    transaction.onerror = () => reject(transaction.error);
    transaction.onabort = () => reject(transaction.error);
  });
}

function renderAttachment(attachment) {
  if (!attachment || !ALLOWED_ATTACHMENT_TYPES.includes(attachment.type)) return "";
  const url = escapeHtml(attachment.dataUrl);
  const filename = escapeHtml(attachment.name);
  if (attachment.type.startsWith("image/")) {
    return `<div class="notice-attachment"><img src="${url}" alt="Attachment: ${filename}">
      <a class="attachment-link" href="${url}" target="_blank" rel="noopener">View Full Image</a>
      <a class="attachment-link" href="${url}" download="${filename}">Download</a></div>`;
  }
  if (attachment.type === "application/pdf") {
    return `<div class="notice-attachment"><iframe src="${url}" title="PDF attachment: ${filename}"></iframe>
      <a class="attachment-link" href="${url}" download="${filename}">Open / Download PDF (${filename})</a></div>`;
  }
  return "";
}

function formatName(username) {
  const localPart = username.trim().split("@")[0].replace(/[._-]+/g, " ");
  return localPart.replace(/\b\w/g, character => character.toUpperCase()) || "GNIMS user";
}

async function renderNotices() {
  const renderId = ++noticeRenderId;
  const query = searchInput.value.trim().toLowerCase();
  const shown = notices.filter(notice => {
    const matchesCategory = selectedFilter === "All"
      || (selectedFilter === "Urgent" ? notice.priority === "Urgent" : notice.category === selectedFilter);
    const text = `${notice.title} ${notice.category} ${notice.description} ${notice.author}`.toLowerCase();
    return matchesCategory && (!query || text.includes(query));
  });
  const isTeacher = currentRole === "TEACHER";
  noticeList.hidden = shown.length === 0;
  emptyState.hidden = shown.length !== 0;
  document.querySelector("#active-count").textContent = notices.length;
  document.querySelector("#urgent-count").textContent = notices.filter(notice => notice.priority === "Urgent").length;
  filterButtons.forEach(button => {
    const selected = button.dataset.filter === selectedFilter;
    button.classList.toggle("is-selected", selected);
    button.setAttribute("aria-pressed", String(selected));
  });
  try {
    const cards = await Promise.all(shown.map(async notice => {
      const attachment = notice.attachmentId ? await getAttachment(notice.attachmentId) : null;
      const priority = notice.priority === "Urgent" ? '<span class="priority-tag">IMPORTANT</span>' : "";
      const removeButton = isTeacher
        ? `<button class="delete-notice" type="button" data-delete="${escapeHtml(notice.id)}">Remove</button>`
        : "";
      return `<article class="notice-card${notice.priority === "Urgent" ? " is-urgent" : ""}">
        <div class="notice-meta"><span class="category-tag">${escapeHtml(notice.category)}</span>${priority}<span class="posted-time">${escapeHtml(notice.posted)}</span></div>
        <h3>${escapeHtml(notice.title)}</h3>
        <p class="notice-description">${escapeHtml(notice.description)}</p>
        ${renderAttachment(attachment)}
        <div class="notice-footer"><span>Posted by</span><span class="notice-author">${escapeHtml(notice.author)}</span><span class="notice-expiry">Expires ${escapeHtml(notice.expiry)}</span>${removeButton}</div>
      </article>`;
    }));
    if (renderId === noticeRenderId) noticeList.innerHTML = cards.join("");
  } catch (error) {
    console.error("Could not load saved notice attachments.", error);
    showToast("Could not load saved attachments in this browser.");
  }
}

roleButtons.forEach(button => {
  button.addEventListener("click", () => {
    currentRole = button.dataset.role;
    roleButtons.forEach(option => {
      const selected = option === button;
      option.classList.toggle("is-selected", selected);
      option.setAttribute("aria-pressed", String(selected));
    });
    document.querySelector("#login-submit").textContent = `Sign in as ${currentRole === "TEACHER" ? "Teacher" : "Student"}`;
  });
});

loginForm.addEventListener("submit", event => {
  event.preventDefault();
  const username = document.querySelector("#username").value.trim();
  const password = document.querySelector("#password").value;
  if (!username || !password) {
    loginError.hidden = false;
    return;
  }

  currentUser = formatName(username);
  loginError.hidden = true;
  loginScreen.hidden = true;
  portalScreen.hidden = false;
  document.body.classList.remove("login-page");
  document.querySelector("#account-name").textContent = currentUser;
  document.querySelector("#account-role").textContent = currentRole === "TEACHER" ? "TEACHER" : "STUDENT";
  document.querySelector("#welcome-title").textContent = `Welcome, ${currentUser}`;
  document.querySelector("#open-post-form").hidden = currentRole !== "TEACHER";
  postForm.hidden = true;
  selectedFilter = "All";
  searchInput.value = "";
  renderNotices();
  window.scrollTo(0, 0);
});

document.querySelector("#logout-button").addEventListener("click", () => {
  loginForm.reset();
  portalScreen.hidden = true;
  loginScreen.hidden = false;
  document.body.classList.add("login-page");
  currentRole = "STUDENT";
  roleButtons.forEach(button => {
    const selected = button.dataset.role === "STUDENT";
    button.classList.toggle("is-selected", selected);
    button.setAttribute("aria-pressed", String(selected));
  });
  document.querySelector("#login-submit").textContent = "Sign in as Student";
  window.scrollTo(0, 0);
});

filterButtons.forEach(button => {
  button.addEventListener("click", () => {
    selectedFilter = button.dataset.filter;
    renderNotices();
  });
});
searchInput.addEventListener("input", renderNotices);

document.querySelector("#open-post-form").addEventListener("click", () => {
  postForm.hidden = !postForm.hidden;
  if (!postForm.hidden) document.querySelector("#notice-title").focus();
});
document.querySelector("#cancel-post").addEventListener("click", () => {
  postForm.reset();
  postForm.hidden = true;
});

const attachmentInput = document.querySelector("#notice-attachment");
attachmentInput.addEventListener("change", () => {
  const file = attachmentInput.files[0];
  if (file && file.size > MAX_ATTACHMENT_BYTES) {
    window.alert("Attachments must be 4 MB or smaller. Please choose another file.");
    attachmentInput.value = "";
  }
});

postForm.addEventListener("submit", async event => {
  event.preventDefault();
  const data = new FormData(postForm);
  const file = attachmentInput.files[0];
  if (file && file.size > MAX_ATTACHMENT_BYTES) {
    window.alert("Attachments must be 4 MB or smaller. Please choose another file.");
    attachmentInput.value = "";
    return;
  }
  if (file && !ALLOWED_ATTACHMENT_TYPES.includes(file.type)) {
    window.alert("Choose a JPG, PNG, WEBP, or PDF file.");
    attachmentInput.value = "";
    return;
  }
  const id = `local-${Date.now()}`;
  if (file) {
    try {
      await saveAttachment(id, file);
    } catch (error) {
      console.error("Could not save the selected notice attachment.", error);
      showToast("Could not save the attachment in this browser. Please try again.");
      return;
    }
  }
  notices.unshift({
    id,
    title: data.get("title").trim(),
    category: data.get("category"),
    priority: data.get("priority"),
    description: data.get("description").trim(),
    author: currentUser,
    posted: "Just now",
    expiry: new Date(`${data.get("expiry")}T00:00:00`).toLocaleDateString("en-GB", { day: "numeric", month: "short" }),
    ...(file ? { attachmentId: id } : {})
  });
  saveNotices();
  selectedFilter = "All";
  searchInput.value = "";
  renderNotices();
  postForm.reset();
  postForm.hidden = true;
  showToast("Notice published.");
});

noticeList.addEventListener("click", async event => {
  const button = event.target.closest("[data-delete]");
  if (!button || currentRole !== "TEACHER") return;
  const notice = notices.find(item => item.id === button.dataset.delete);
  if (notice && notice.attachmentId) {
    try {
      await removeAttachment(notice.attachmentId);
    } catch (error) {
      console.error("Could not remove the notice attachment from this browser.", error);
      showToast("Could not remove the saved attachment. Please try again.");
      return;
    }
  }
  notices = notices.filter(notice => notice.id !== button.dataset.delete);
  saveNotices();
  renderNotices();
  showToast("Notice removed.");
});

function setDefaultExpiry() {
  const expiry = new Date();
  expiry.setDate(expiry.getDate() + 15);
  const localDate = new Date(expiry.getTime() - expiry.getTimezoneOffset() * 60000).toISOString().slice(0, 10);
  document.querySelector("#notice-expiry").value = localDate;
  document.querySelector("#notice-expiry").min = new Date().toISOString().slice(0, 10);
}

setDefaultExpiry();
