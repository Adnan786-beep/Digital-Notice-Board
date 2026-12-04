const STORAGE_KEY = "gnims-campus-board-notices-v1";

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

function formatName(username) {
  const localPart = username.trim().split("@")[0].replace(/[._-]+/g, " ");
  return localPart.replace(/\b\w/g, character => character.toUpperCase()) || "GNIMS user";
}

function renderNotices() {
  const query = searchInput.value.trim().toLowerCase();
  const shown = notices.filter(notice => {
    const matchesCategory = selectedFilter === "All"
      || (selectedFilter === "Urgent" ? notice.priority === "Urgent" : notice.category === selectedFilter);
    const text = `${notice.title} ${notice.category} ${notice.description} ${notice.author}`.toLowerCase();
    return matchesCategory && (!query || text.includes(query));
  });
  const isTeacher = currentRole === "TEACHER";
  noticeList.innerHTML = shown.map(notice => {
    const priority = notice.priority === "Urgent" ? '<span class="priority-tag">IMPORTANT</span>' : "";
    const removeButton = isTeacher
      ? `<button class="delete-notice" type="button" data-delete="${escapeHtml(notice.id)}">Remove</button>`
      : "";
    return `<article class="notice-card${notice.priority === "Urgent" ? " is-urgent" : ""}">
      <div class="notice-meta"><span class="category-tag">${escapeHtml(notice.category)}</span>${priority}<span class="posted-time">${escapeHtml(notice.posted)}</span></div>
      <h3>${escapeHtml(notice.title)}</h3>
      <p class="notice-description">${escapeHtml(notice.description)}</p>
      <div class="notice-footer"><span>Posted by</span><span class="notice-author">${escapeHtml(notice.author)}</span><span class="notice-expiry">Expires ${escapeHtml(notice.expiry)}</span>${removeButton}</div>
    </article>`;
  }).join("");
  noticeList.hidden = shown.length === 0;
  emptyState.hidden = shown.length !== 0;
  document.querySelector("#active-count").textContent = notices.length;
  document.querySelector("#urgent-count").textContent = notices.filter(notice => notice.priority === "Urgent").length;
  filterButtons.forEach(button => {
    const selected = button.dataset.filter === selectedFilter;
    button.classList.toggle("is-selected", selected);
    button.setAttribute("aria-pressed", String(selected));
  });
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

postForm.addEventListener("submit", event => {
  event.preventDefault();
  const data = new FormData(postForm);
  notices.unshift({
    id: `local-${Date.now()}`,
    title: data.get("title").trim(),
    category: data.get("category"),
    priority: data.get("priority"),
    description: data.get("description").trim(),
    author: currentUser,
    posted: "Just now",
    expiry: new Date(`${data.get("expiry")}T00:00:00`).toLocaleDateString("en-GB", { day: "numeric", month: "short" })
  });
  saveNotices();
  selectedFilter = "All";
  searchInput.value = "";
  renderNotices();
  postForm.reset();
  postForm.hidden = true;
  showToast("Notice published.");
});

noticeList.addEventListener("click", event => {
  const button = event.target.closest("[data-delete]");
  if (!button || currentRole !== "TEACHER") return;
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
