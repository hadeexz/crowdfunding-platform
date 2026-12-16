// Create a campaign, or edit one (campaign-form.html?id=5)

const editId = new URLSearchParams(location.search).get("id");
const form = document.getElementById("campaign-form");
const message = document.getElementById("message");
const notice = document.getElementById("notice");

let original = null;   // the campaign as loaded, used to send only what changed

if (!getSession()) {
    location.href = "login.html?next=" + encodeURIComponent(location.pathname.split("/").pop() + location.search);
}

function say(text, linkText, href) {
    notice.textContent = text + " ";
    if (href) {
        const link = element("a", linkText);
        link.href = href;
        notice.append(link);
    }
    notice.hidden = false;
}

// The deadline is stored in UTC, so "Z" is added before doing date maths
function totalDays(c) {
    return Math.round((new Date(c.deadline + "Z") - new Date(c.startDate + "Z")) / 86400000);
}

function fillForm(c) {
    form.elements.title.value = c.title;
    form.elements.category.value = c.category;
    form.elements.description.value = c.description;
    form.elements.imageUrl.value = c.imageUrl || "";
    form.elements.goalAmount.value = c.goalAmount;
    form.elements.durationDays.value = totalDays(c);

    // After the first donation the backend allows only a higher goal
    if (Number(c.currentAmount) > 0) {
        for (const field of ["title", "category", "description", "imageUrl", "durationDays"]) {
            form.elements[field].disabled = true;
        }
        form.elements.goalAmount.min = Number(c.goalAmount) + 1;
        document.getElementById("goal-hint").textContent =
            "Donations have started, so you can only raise the goal. Now: " + rupees(c.goalAmount) + ".";
        say("Donations have started. Only the goal can be increased.");
    }
}

async function start() {
    try {
        const me = await api("/api/auth/me");
        message.textContent = "";

        if (me.accountType === "DONOR" || me.accountType === "ADMIN") {
            say("Only creators and organizations can start campaigns.", "Create a creator account", "register.html?type=CREATOR");
            return;
        }
        if (me.verificationStatus !== "VERIFIED") {
            say("Your account must be verified first.", "Go to verification", "kyc.html");
            return;
        }

        if (editId) {
            if (!/^\d+$/.test(editId)) throw new Error("Campaign not found");
            document.getElementById("heading").innerHTML = "Edit your <em>campaign</em>";
            document.getElementById("subheading").textContent = "Changes are saved straight away.";
            document.getElementById("save").textContent = "Save changes";
            original = await api("/api/campaigns/" + editId);
            if (original.creatorId !== me.id) throw new Error("You can only edit your own campaigns.");
            if (original.status !== "ACTIVE" && original.status !== "GOAL_REACHED") {
                throw new Error("This campaign can no longer be edited.");
            }
            fillForm(original);
        }
        form.hidden = false;
    } catch (problem) {
        message.textContent = problem.message;
    }
}

function createBody(data) {
    const body = {
        title: data.title.trim(),
        description: data.description.trim(),
        category: data.category,
        goalAmount: Number(data.goalAmount),
        durationDays: Number(data.durationDays)
    };
    if (data.imageUrl.trim()) body.imageUrl = data.imageUrl.trim();
    return body;
}

// For editing: only the fields that really changed
function changes(data) {
    const now = {
        title: data.title.trim(), description: data.description.trim(), category: data.category,
        imageUrl: data.imageUrl.trim(), goalAmount: Number(data.goalAmount), durationDays: Number(data.durationDays)
    };
    const before = {
        title: original.title, description: original.description, category: original.category,
        imageUrl: original.imageUrl || "", goalAmount: Number(original.goalAmount), durationDays: totalDays(original)
    };
    const body = {};
    for (const field of Object.keys(now)) {
        if (form.elements[field].disabled) continue;
        if (field === "imageUrl" && !now.imageUrl) continue;   // an empty link means "no change"
        if (now[field] !== before[field]) body[field] = now[field];
    }
    return body;
}

form.addEventListener("submit", async event => {
    event.preventDefault();
    const error = form.querySelector(".error");
    const button = form.querySelector(".submit");
    error.textContent = "";
    button.disabled = true;

    try {
        const data = Object.fromEntries(new FormData(form));
        // Disabled fields are not in FormData, so read them from the form itself
        for (const field of ["title", "category", "description", "imageUrl", "durationDays"]) {
            data[field] = form.elements[field].value;
        }
        data.goalAmount = form.elements.goalAmount.value;

        let saved;
        if (editId) {
            const body = changes(data);
            if (!Object.keys(body).length) throw new Error("You have not changed anything.");
            saved = await api("/api/campaigns/" + editId, "PATCH", body);
        } else {
            saved = await api("/api/campaigns", "POST", createBody(data));
        }
        location.href = "campaign.html?id=" + saved.id;
    } catch (problem) {
        error.textContent = problem.message;
        button.disabled = false;
    }
});

if (getSession()) start();
