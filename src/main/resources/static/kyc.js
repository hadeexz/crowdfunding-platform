// Creator verification (KYC) page

const box = document.getElementById("status-box");
const form = document.getElementById("kyc-form");
const message = document.getElementById("message");

const DOCUMENT_NAMES = {
    AADHAAR: "Aadhaar", PAN: "PAN", PASSPORT: "Passport", VOTER_ID: "Voter ID",
    DRIVING_LICENSE: "Driving licence", ORG_REGISTRATION: "Organization registration"
};

if (!getSession()) {
    location.href = "login.html?next=" + encodeURIComponent("kyc.html");
}

function show(className, title, text, extra) {
    box.className = "status-box " + className;
    box.replaceChildren(element("h2", title), element("p", text));
    if (extra) box.append(extra);
    box.hidden = false;
}

// A small table of what was submitted. Text only, so nothing can inject code.
function submittedDetails(kyc) {
    const list = document.createElement("dl");
    const when = new Date(kyc.submittedAt + "Z").toLocaleDateString("en-IN",
        { day: "numeric", month: "short", year: "numeric" });
    for (const [name, value] of [
        ["Document", DOCUMENT_NAMES[kyc.documentType] || kyc.documentType],
        ["Number", kyc.documentNumberMasked],
        ["Submitted", when]
    ]) {
        list.append(element("dt", name), element("dd", value));
    }
    return list;
}

function fillDocumentTypes(accountType) {
    const types = accountType === "ORGANIZATION"
        ? ["ORG_REGISTRATION"]
        : ["AADHAAR", "PAN", "PASSPORT", "VOTER_ID", "DRIVING_LICENSE"];
    const select = form.elements.documentType;
    select.replaceChildren(...types.map(type => {
        const option = element("option", DOCUMENT_NAMES[type]);
        option.value = type;
        return option;
    }));
}

async function latestSubmission() {
    try {
        return await api("/api/kyc/me");
    } catch (problem) {
        return null;   // nothing submitted yet
    }
}

async function load() {
    try {
        // Ask the server, because the status may have changed since login
        const me = await api("/api/auth/me");
        message.textContent = "";
        form.hidden = true;
        box.hidden = true;

        switch (me.verificationStatus) {
            case "NOT_REQUIRED": {
                const link = element("a", "Create a creator account");
                link.href = "register.html?type=CREATOR";
                show("", "Verification is for creators",
                    "Donor accounts do not need it. To raise money, register as a creator or organization.", link);
                break;
            }
            case "PENDING": {
                const kyc = await latestSubmission();
                show("PENDING", "Under review",
                    "Thank you. An admin will check your document soon.", kyc && submittedDetails(kyc));
                break;
            }
            case "VERIFIED": {
                const link = element("a", "Browse campaigns");
                link.href = "campaigns.html";
                show("", "You are verified", "You can create campaigns now.", link);
                break;
            }
            default: {   // NOT_SUBMITTED or REJECTED
                if (me.verificationStatus === "REJECTED") {
                    const kyc = await latestSubmission();
                    show("REJECTED", "Not approved",
                        (kyc && kyc.remarks ? "Reason: " + kyc.remarks + ". " : "") + "Please submit again.");
                }
                fillDocumentTypes(me.accountType);
                form.hidden = false;
            }
        }
    } catch (problem) {
        message.textContent = "Could not load this page. " + problem.message;
    }
}

form.addEventListener("submit", async event => {
    event.preventDefault();
    const error = form.querySelector(".error");
    const button = form.querySelector(".submit");
    error.textContent = "";
    button.disabled = true;

    try {
        await api("/api/kyc", "POST", Object.fromEntries(new FormData(form)));
        form.reset();
        await load();
    } catch (problem) {
        error.textContent = problem.message;
    }
    button.disabled = false;
});

if (getSession()) load();
