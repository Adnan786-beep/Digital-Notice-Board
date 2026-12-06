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
    author: "Prof. Ifrah Kampoo (Advanced Java)",
    authorEmail: "ifrah.teacher@gnims.com",
    subject: "Advanced Java",
    posted: "Today",
    expiry: "20 Dec",
    expiryDate: "2027-01-20",
    comments: []
  },
  {
    id: "case-study",
    title: "Management case study presentations",
    category: "Academic",
    priority: "Normal",
    description: "Final-year groups should submit their presentation decks to the course coordinator by Friday. Presentation slots will be shared in class.",
    author: "Prof. Mansi (SPM)",
    authorEmail: "mansi@gnims.com",
    subject: "Software Project Management (SPM)",
    posted: "Yesterday",
    expiry: "15 Dec",
    expiryDate: "2026-12-15",
    comments: []
  },
  {
    id: "winter-social",
    title: "GNIMS Winter Social",
    category: "Events",
    priority: "Normal",
    description: "Join friends for an evening of music, food and activities. Open to students and faculty.",
    author: "Student Council",
    authorEmail: "",
    posted: "2 days ago",
    expiry: "18 Dec",
    expiryDate: "2026-12-18",
    comments: []
  },
  {
    id: "placement-workshop",
    title: "Resume and interview preparation workshop",
    category: "Placement",
    priority: "Normal",
    description: "The placement cell is hosting a practical session on interview preparation. Contact your class coordinator for registration details.",
    author: "GNIMS Placement Cell",
    authorEmail: "",
    posted: "3 days ago",
    expiry: "19 Dec",
    expiryDate: "2026-12-19",
    comments: []
  }
];

const loginScreen = document.querySelector("#login-screen");
const portalScreen = document.querySelector("#portal-screen");
const loginForm = document.querySelector("#login-form");
const roleSelector = document.querySelector("#role-selector");
const passwordDialog = document.querySelector("#password-dialog");
const loginError = document.querySelector("#login-error");
const loginErrorMessage = loginError.querySelector(".login-error-message");
const changePasswordDialog = document.querySelector("#change-password-dialog");
const changePasswordForm = document.querySelector("#change-password-form");
const changePasswordError = document.querySelector("#change-password-error");
const noticeList = document.querySelector("#notice-list");
const searchInput = document.querySelector("#notice-search");
const emptyState = document.querySelector("#empty-state");
const postForm = document.querySelector("#post-form");
const postDialog = document.querySelector("#post-dialog");
const toast = document.querySelector("#toast");
const filterButtons = [...document.querySelectorAll(".filter-button")];
let currentRole = "STUDENT";
let currentUser = "";
let currentEmail = "";
let currentRollNo = "";
let currentSubject = "";
let selectedFilter = "All";
let toastTimeout;
let noticeRenderId = 0;
const CONNECTION_ERROR = "Unable to connect to the authentication service right now. Please try again in a moment.";

document.querySelector("#forgot-password").addEventListener("click", () => passwordDialog.showModal());

function showToast(message) {
  toast.textContent = message;
  toast.classList.add("is-visible");
  clearTimeout(toastTimeout);
  toastTimeout = setTimeout(() => toast.classList.remove("is-visible"), 2600);
}

function showLoginError(message) {
  loginErrorMessage.textContent = message;
  loginError.hidden = false;
}

function clearLoginError() {
  loginErrorMessage.textContent = "";
  loginError.hidden = true;
}

async function postJson(url, body) {
  let response;
  try {
    response = await fetch(url, {
      method: "POST",
      credentials: "same-origin",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(body)
    });
  } catch {
    throw new Error(CONNECTION_ERROR);
  }

  let payload;
  try {
    payload = await response.json();
  } catch {
    throw new Error(CONNECTION_ERROR);
  }
  if (!response.ok) throw new Error(payload.message || CONNECTION_ERROR);
  return payload;
}

async function enterPortal(user) {
  currentUser = user.fullName;
  currentEmail = user.username;
  currentRollNo = user.rollNo || "";
  currentSubject = user.subject || "";
  currentRole = user.role;
  roleSelector.value = currentRole;
  clearLoginError();
  loginScreen.hidden = true;
  portalScreen.hidden = false;
  document.body.classList.remove("login-page");
  document.querySelector("#account-name").textContent = currentUser;
  document.querySelector("#account-role").textContent = currentRole;
  document.querySelector("#welcome-title").textContent = `Welcome, ${currentUser}`;
  document.querySelector("#open-post-form").hidden = currentRole !== "PROFESSOR" && currentRole !== "COORDINATOR";
  selectedFilter = "All";
  searchInput.value = "";
  await renderNotices();
  window.scrollTo(0, 0);
}

function readNotices() {
  const saved = localStorage.getItem(STORAGE_KEY);
  if (!saved) return [...initialNotices];
  try {
    const parsed = JSON.parse(saved);
    if (!Array.isArray(parsed)) throw new TypeError("Saved notices are not a list.");
    return parsed.map(notice => {
      const authorEmail = notice.authorEmail || (
        notice.author && notice.author.toLowerCase().includes("ifrah")
          ? (notice.author.toLowerCase().includes("coordinator") ? "ifrah.kampoo@gnims.com" : "ifrah.teacher@gnims.com")
          : notice.author && notice.author.toLowerCase().includes("mansi") ? "mansi@gnims.com"
            : notice.author && notice.author.toLowerCase().includes("lohita") ? "lohita@gnims.com" : ""
      );
      const subject = notice.subject || (
        authorEmail === "ifrah.teacher@gnims.com" ? "Advanced Java"
          : authorEmail === "mansi@gnims.com" ? "Software Project Management (SPM)"
            : authorEmail === "lohita@gnims.com" ? "Digital Marketing"
              : authorEmail === "ifrah.kampoo@gnims.com" ? "MCA Coordinator" : ""
      );
      return {
        ...notice,
        category: notice.category === "Academics" ? "Academic"
          : notice.category === "Placements" ? "Placement" : notice.category,
        authorEmail,
        subject,
        expiryDate: notice.expiryDate || legacyExpiryDate(notice.expiry),
        comments: Array.isArray(notice.comments) ? notice.comments : []
      };
    });
  } catch (error) {
    console.error("Could not read saved notices; displaying the sample notices instead.", error);
    showToast("Saved notice data could not be read. Showing sample notices.");
    return [...initialNotices];
  }
}

function legacyExpiryDate(expiry) {
  const parsed = new Date(`${expiry || ""} ${new Date().getFullYear()}`);
  if (Number.isNaN(parsed.getTime())) return "9999-12-31";
  const localDate = new Date(parsed.getTime() - parsed.getTimezoneOffset() * 60000).toISOString().slice(0, 10);
  return localDate;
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

async function renderNotices() {
  const renderId = ++noticeRenderId;
  const openCommentThreads = new Set([...noticeList.querySelectorAll("details.comments-thread[open]")]
    .map(thread => thread.dataset.noticeComments));
  const query = searchInput.value.trim().toLowerCase();
  const today = new Date(Date.now() - new Date().getTimezoneOffset() * 60000).toISOString().slice(0, 10);
  const visibleNotices = notices.filter(notice => {
    if (currentRole === "STUDENT") return notice.expiryDate >= today;
    if (currentRole === "PROFESSOR") return notice.authorEmail === currentEmail;
    return currentRole === "COORDINATOR";
  });
  const shown = visibleNotices.filter(notice => {
    const matchesCategory = selectedFilter === "All"
      || (selectedFilter === "Urgent" ? notice.priority === "Urgent" : notice.category === selectedFilter);
    const text = `${notice.title} ${notice.category} ${notice.description} ${notice.author} ${(notice.comments || []).map(comment => comment.text).join(" ")}`.toLowerCase();
    return matchesCategory && (!query || text.includes(query));
  });
  const canManage = currentRole === "PROFESSOR" || currentRole === "COORDINATOR";
  noticeList.hidden = shown.length === 0;
  emptyState.hidden = shown.length !== 0;
  document.querySelector("#active-count").textContent = visibleNotices.length;
  document.querySelector("#urgent-count").textContent = visibleNotices.filter(notice => notice.priority === "Urgent").length;
  document.querySelector("#coordinator-banner").hidden = currentRole !== "COORDINATOR";
  filterButtons.forEach(button => {
    const selected = button.dataset.filter === selectedFilter;
    button.classList.toggle("is-selected", selected);
    button.setAttribute("aria-pressed", String(selected));
  });
  try {
    const cards = await Promise.all(shown.map(async notice => {
      const attachment = notice.attachmentId ? await getAttachment(notice.attachmentId) : null;
      const priority = notice.priority === "Urgent" ? '<span class="priority-tag">IMPORTANT</span>' : "";
      const removeButton = canManage
        ? `<button class="delete-notice" type="button" data-delete="${escapeHtml(notice.id)}">Remove</button>`
        : "";
      const comments = (notice.comments || []).map(comment => `
        <article class="notice-comment">
          <div class="comment-meta"><strong>${escapeHtml(comment.name)}</strong><span class="comment-role">${escapeHtml(comment.label)}</span><time>${escapeHtml(comment.createdAt)}</time></div>
          <p>${escapeHtml(comment.text)}</p>
        </article>`).join("");
      return `<article class="notice-card${notice.priority === "Urgent" ? " is-urgent" : ""}">
        <div class="notice-meta"><span class="category-tag">${escapeHtml(notice.category)}</span>${priority}<span class="posted-time">${escapeHtml(notice.posted)}</span></div>
        <h3>${escapeHtml(notice.title)}</h3>
        <p class="notice-description">${escapeHtml(notice.description)}</p>
        ${renderAttachment(attachment)}
        <details class="comments-thread" data-notice-comments="${escapeHtml(notice.id)}">
          <summary>Questions &amp; Comments (${(notice.comments || []).length})</summary>
          <div class="comment-list">${comments || '<p class="no-comments">No questions or replies yet.</p>'}</div>
          <form class="comment-form" data-comment="${escapeHtml(notice.id)}">
            <label class="sr-only" for="comment-${escapeHtml(notice.id)}">${currentRole === "STUDENT" ? "Ask a question" : "Reply to this notice"}</label>
            <textarea id="comment-${escapeHtml(notice.id)}" name="comment" rows="2" maxlength="2000" placeholder="${currentRole === "STUDENT" ? "Ask a question about this notice..." : "Reply to this notice..."}" required></textarea>
            <button class="secondary-button" type="submit">Ask / Reply</button>
          </form>
        </details>
        <div class="notice-footer"><span>Posted by</span><span class="notice-author">${escapeHtml(notice.author)}</span>${notice.subject ? `<span class="subject-tag">${escapeHtml(notice.subject)}</span>` : ""}<span class="notice-expiry">Expires ${escapeHtml(notice.expiry)}</span>${removeButton}</div>
      </article>`;
    }));
    if (renderId === noticeRenderId) {
      noticeList.innerHTML = cards.join("");
      noticeList.querySelectorAll("details.comments-thread").forEach(thread => {
        if (openCommentThreads.has(thread.dataset.noticeComments)) thread.open = true;
      });
    }
  } catch (error) {
    console.error("Could not load saved notice attachments.", error);
    showToast("Could not load saved attachments in this browser.");
  }
}

roleSelector.addEventListener("change", () => {
  clearLoginError();
  currentRole = roleSelector.value;
  const roleLabel = currentRole === "PROFESSOR" ? "Teacher / Professor" : currentRole === "COORDINATOR" ? "MCA Coordinator" : "Student";
  document.querySelector("#login-submit").textContent = `Sign in as ${roleLabel}`;
});

document.querySelector("#username").addEventListener("input", clearLoginError);
document.querySelector("#password").addEventListener("input", clearLoginError);

loginForm.addEventListener("submit", async event => {
  event.preventDefault();
  const username = document.querySelector("#username").value.trim().toLowerCase();
  const password = document.querySelector("#password").value;
  currentRole = roleSelector.value;
  clearLoginError();
  try {
    const result = await postJson("/api/login", { username, password, role: currentRole });
    await enterPortal(result.user);
  } catch (error) {
    showLoginError(error.message);
  }
});

document.querySelector("#logout-button").addEventListener("click", async () => {
  try {
    await postJson("/api/logout", {});
  } catch (error) {
    showToast(error.message);
    return;
  }
  loginForm.reset();
  clearLoginError();
  portalScreen.hidden = true;
  loginScreen.hidden = false;
  document.body.classList.add("login-page");
  currentRole = "STUDENT";
  roleSelector.value = "STUDENT";
  currentEmail = "";
  currentUser = "";
  currentRollNo = "";
  currentSubject = "";
  document.querySelector("#login-submit").textContent = "Sign in as Student";
  window.scrollTo(0, 0);
});

function showChangePasswordError(message) {
  changePasswordError.textContent = message;
  changePasswordError.hidden = false;
}

function clearChangePasswordError() {
  changePasswordError.textContent = "";
  changePasswordError.hidden = true;
}

function closeChangePasswordDialog() {
  if (!changePasswordDialog.open || changePasswordDialog.classList.contains("is-closing")) return;
  changePasswordDialog.classList.add("is-closing");
  setTimeout(() => {
    if (changePasswordDialog.open) changePasswordDialog.close();
    changePasswordDialog.classList.remove("is-closing");
  }, 140);
}

document.querySelector("#open-change-password").addEventListener("click", () => {
  changePasswordForm.reset();
  clearChangePasswordError();
  changePasswordDialog.showModal();
  document.querySelector("#current-password").focus();
});
document.querySelector("#close-change-password").addEventListener("click", closeChangePasswordDialog);
document.querySelector("#cancel-change-password").addEventListener("click", closeChangePasswordDialog);
changePasswordDialog.addEventListener("cancel", event => {
  event.preventDefault();
  closeChangePasswordDialog();
});
changePasswordDialog.addEventListener("keydown", event => {
  if (event.key === "Escape") {
    event.preventDefault();
    closeChangePasswordDialog();
  }
});
changePasswordForm.querySelectorAll("input").forEach(input => {
  input.addEventListener("input", clearChangePasswordError);
});
document.querySelectorAll(".password-toggle").forEach(button => {
  button.addEventListener("click", () => {
    const input = document.getElementById(button.dataset.passwordTarget);
    input.type = input.type === "password" ? "text" : "password";
    const visible = input.type === "text";
    button.textContent = visible ? "Hide" : "Show";
    button.setAttribute("aria-label", `${visible ? "Hide" : "Show"} ${input.id.replaceAll("-", " ")}`);
  });
});
changePasswordForm.addEventListener("submit", async event => {
  event.preventDefault();
  clearChangePasswordError();
  const currentPassword = changePasswordForm.elements.currentPassword.value;
  const newPassword = changePasswordForm.elements.newPassword.value;
  const confirmNewPassword = changePasswordForm.elements.confirmNewPassword.value;
  if (!currentPassword || !newPassword || !confirmNewPassword) {
    showChangePasswordError("Please complete all password fields.");
    return;
  }
  if (newPassword.length < 6) {
    showChangePasswordError("Your new password must be at least 6 characters long.");
    return;
  }
  if (newPassword === currentPassword) {
    showChangePasswordError("Your new password must be different from your current password.");
    return;
  }
  if (newPassword !== confirmNewPassword) {
    showChangePasswordError("The new password and confirmation do not match.");
    return;
  }
  try {
    const result = await postJson("/api/change-password", { currentPassword, newPassword, confirmNewPassword });
    changePasswordForm.reset();
    closeChangePasswordDialog();
    showToast(result.message);
  } catch (error) {
    showChangePasswordError(error.message);
  }
});

async function restoreSession() {
  let response;
  try {
    response = await fetch("/api/session", { credentials: "same-origin", cache: "no-store" });
  } catch {
    showLoginError(CONNECTION_ERROR);
    return;
  }
  if (response.status === 401) return;
  let result;
  try {
    result = await response.json();
  } catch {
    showLoginError(CONNECTION_ERROR);
    return;
  }
  if (!response.ok) {
    showLoginError(result.message || CONNECTION_ERROR);
    return;
  }
  await enterPortal(result.user);
}

filterButtons.forEach(button => {
  button.addEventListener("click", () => {
    selectedFilter = button.dataset.filter;
    renderNotices();
  });
});
searchInput.addEventListener("input", renderNotices);

document.querySelector("#open-post-form").addEventListener("click", () => {
  postDialog.showModal();
  document.querySelector("#notice-title").focus();
});
function closePostDialog() {
  if (!postDialog.open || postDialog.classList.contains("is-closing")) return;
  postDialog.classList.add("is-closing");
  setTimeout(() => {
    if (postDialog.open) postDialog.close();
    postDialog.classList.remove("is-closing");
  }, 140);
}
postDialog.addEventListener("cancel", event => {
  event.preventDefault();
  closePostDialog();
});
postDialog.addEventListener("keydown", event => {
  if (event.key === "Escape") {
    event.preventDefault();
    closePostDialog();
  }
});
document.querySelector("#close-post").addEventListener("click", closePostDialog);
document.querySelector("#cancel-post").addEventListener("click", closePostDialog);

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
  if (currentRole !== "PROFESSOR" && currentRole !== "COORDINATOR") return;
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
    authorEmail: currentEmail,
    subject: currentSubject,
    posted: "Just now",
    expiry: new Date(`${data.get("expiry")}T00:00:00`).toLocaleDateString("en-GB", { day: "numeric", month: "short" }),
    expiryDate: data.get("expiry"),
    comments: [],
    ...(file ? { attachmentId: id } : {})
  });
  saveNotices();
  selectedFilter = "All";
  searchInput.value = "";
  renderNotices();
  postForm.reset();
  closePostDialog();
  showToast("Notice published.");
});

noticeList.addEventListener("click", async event => {
  const button = event.target.closest("[data-delete]");
  if (!button || (currentRole !== "PROFESSOR" && currentRole !== "COORDINATOR")) return;
  const notice = notices.find(item => item.id === button.dataset.delete);
  if (!notice || (currentRole === "PROFESSOR" && notice.authorEmail !== currentEmail)) return;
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

noticeList.addEventListener("submit", async event => {
  const form = event.target.closest("[data-comment]");
  if (!form) return;
  event.preventDefault();
  const notice = notices.find(item => item.id === form.dataset.comment);
  const text = new FormData(form).get("comment").trim();
  if (!notice || !text || text.length > 2000) return;
  notice.comments = Array.isArray(notice.comments) ? notice.comments : [];
  notice.comments.push({
    name: currentUser,
    label: currentRole === "STUDENT" ? (currentRollNo || "Student") : "Faculty",
    text,
    createdAt: new Date().toLocaleString()
  });
  saveNotices();
  await renderNotices();
  showToast(currentRole === "STUDENT" ? "Question posted." : "Reply posted.");
});
function setDefaultExpiry() {
  const expiry = new Date();
  expiry.setDate(expiry.getDate() + 15);
  const localDate = new Date(expiry.getTime() - expiry.getTimezoneOffset() * 60000).toISOString().slice(0, 10);
  document.querySelector("#notice-expiry").value = localDate;
  document.querySelector("#notice-expiry").min = new Date().toISOString().slice(0, 10);
}

setDefaultExpiry();
restoreSession();
