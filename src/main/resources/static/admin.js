// Admin panel: approve or reject creator verification requests

const message = document.getElementById("message");
const result = document.getElementById("result");
const list = document.getElementById("requests");
const dialog = document.getElementById("reject-dialog");
const rejectForm = document.getElementById("reject-form");

let status = "PENDING";
let latestRequest = 0;   // a slow old answer must not replace a newer one
let rejecting = null;    // the request being rejected

const session = getSession();
if (!session) {
    location.href = "login.html?next=admin.html";
}

const DOCUMENT_NAMES = {
    AADHAAR: "Aadhaar", PAN: "PAN", PASSPORT: "Passport", VOTER_ID: "Voter ID",
    DRIVING_LICENSE: "Driving licence", ORG_REGISTRATION: "Organization registration"
};

function tell(text) {
    result.textContent = text;
    result.hidden = !text;
}

function formatDate(value) {
    return new Date(value + "Z").toLocaleString("en-IN",
        { day: "numeric", month: "short", year: "numeric", hour: "2-digit", minute: "2-digit" });
}

function requestCard(k) {
    const item = document.createElement("li");
    item.className = "request";

    const details = document.createElement("dl");
    for (const [name, value] of [
        ["Account", k.accountType.toLowerCase()],
        ["Document", DOCUMENT_NAMES[k.documentType] || k.documentType],
        ["Number", k.documentNumberMasked],
        ["Submitted", formatDate(k.submittedAt)]
    ]) {
        details.append(element("dt", name), element("dd", value));
    }

    item.append(element("h3", k.userFullName), element("p", k.userEmail), details);
    item.children[1].className = "who";

    // Only a real https link becomes clickable. Opens in a new tab with no access to this page.
    if (/^https:\/\//.test(k.documentFileUrl)) {
        const link = element("a", "Open the document");
        link.href = k.documentFileUrl;
        link.target = "_blank";
        link.rel = "noopener noreferrer";
        link.className = "doc";
        item.append(link);
    }

    if (k.status === "PENDING") {
        const buttons = document.createElement("div");
        buttons.className = "buttons";
        const approve = element("button", "Approve");
        const reject = element("button", "Reject");
        reject.className = "reject";

        approve.addEventListener("click", () => decide(k, approve, () =>
            api("/api/admin/kyc/" + k.id + "/approve", "POST")));
        reject.addEventListener("click", () => {
            rejecting = k;
            rejectForm.reset();
            rejectForm.querySelector(".error").textContent = "";
            document.getElementById("reject-who").textContent = k.userFullName + " · " + k.userEmail;
            dialog.showModal();
        });
        buttons.append(approve, reject);
        item.append(buttons);
    } else {
        item.append(element("p", (k.status === "APPROVED" ? "Approved " : "Rejected ") + formatDate(k.reviewedAt)
            + (k.remarks ? " · Reason: " + k.remarks : "")));
        item.lastChild.className = "remarks";
    }
    return item;
}

async function decide(k, button, action) {
    button.disabled = true;
    tell("");
    try {
        await action();
        tell((k.status === "PENDING" ? "Done: " : "") + k.userFullName + " was updated.");
        await load();
    } catch (problem) {
        tell(problem.message);
        button.disabled = false;
    }
}

async function load() {
    const request = ++latestRequest;
    message.textContent = "Loading...";
    try {
        const rows = await api("/api/admin/kyc?status=" + status);
        if (request !== latestRequest) return;
        list.replaceChildren(...rows.map(requestCard));
        message.textContent = rows.length ? "" : "Nothing here.";
    } catch (problem) {
        if (request !== latestRequest) return;
        list.replaceChildren();
        message.textContent = problem.message === "You do not have permission to do this"
            ? "This page is for admins only." : "Could not load. " + problem.message;
    }
}

document.getElementById("tabs").addEventListener("click", event => {
    const tab = event.target.closest("button");
    if (!tab) return;
    document.querySelectorAll("#tabs button").forEach(b => b.classList.toggle("on", b === tab));
    status = tab.dataset.status;
    tell("");
    load();
});

rejectForm.addEventListener("submit", async event => {
    event.preventDefault();
    const button = rejectForm.querySelector(".submit");
    const error = rejectForm.querySelector(".error");
    button.disabled = true;
    try {
        await api("/api/admin/kyc/" + rejecting.id + "/reject", "POST",
            { remarks: rejectForm.elements.remarks.value.trim() });
        dialog.close();
        tell(rejecting.userFullName + " was rejected.");
        await load();
    } catch (problem) {
        error.textContent = problem.message;
    }
    button.disabled = false;
});
document.getElementById("reject-cancel").addEventListener("click", () => dialog.close());

if (session) load();   // the server checks the admin role; this page is only the screen
