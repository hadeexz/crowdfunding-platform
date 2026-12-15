// One campaign: details, supporters and donating

const id = new URLSearchParams(location.search).get("id");
const $ = selector => document.querySelector(selector);
const form = $("#donate-form");
const popup = $("#payment");

let order = null;   // the donation waiting for payment

function showNotice(text) {
    const notice = $("#notice");
    notice.textContent = text;
    notice.hidden = !text;
}

async function loadCampaign() {
    const c = await api("/api/campaigns/" + id);

    document.title = c.title + " | GiveLives";
    $("#category").textContent = c.category.replaceAll("_", " ");
    $("#title").textContent = c.title;
    $("#creator").textContent = "by " + c.creatorName;
    $("#description").textContent = c.description;

    if (c.imageUrl) {
        const image = $("#image");
        image.onload = () => image.hidden = false;
        image.src = c.imageUrl;
    }

    $("#raised").textContent = rupees(c.currentAmount);
    $("#goal").textContent = "raised of " + rupees(c.goalAmount);
    $("#bar").value = c.progressPercent;

    // The backend stores the deadline in UTC, so "Z" is added before reading it
    const ends = new Date(c.deadline + "Z").toLocaleDateString("en-IN",
        { day: "numeric", month: "short", year: "numeric" });
    $("#meta").textContent = c.status === "ACTIVE"
        ? c.daysLeft + " days left · ends " + ends
        : (STATUS_NAMES[c.status] || c.status);

    showDonateArea(c);
    $("#detail").hidden = false;
    $("#message").textContent = "";
}

// Decides what the visitor sees: the form, a login link or a reason
function showDonateArea(c) {
    const session = getSession();
    form.hidden = true;

    if (c.status !== "ACTIVE") {
        showNotice("This campaign is not accepting donations now.");
    } else if (!session) {
        const link = document.createElement("a");
        link.href = "login.html?next=" + encodeURIComponent("campaign.html?id=" + c.id);
        link.textContent = "Log in to donate";
        $("#notice").replaceChildren(link);
        $("#notice").hidden = false;
    } else if (session.user.id === c.creatorId) {
        showNotice("This is your campaign, so you cannot donate to it.");
    } else if (session.user.role === "ADMIN") {
        showNotice("Admin accounts cannot donate.");
    } else {
        form.hidden = false;
        const amount = form.elements.amount;
        amount.max = c.remainingAmount;
        amount.min = Math.min(100, c.remainingAmount);   // same rule as the backend
    }
}

async function loadSupporters() {
    const page = await api("/api/campaigns/" + id + "/donations?size=10");
    const rows = page.content.map(donor => {
        const row = document.createElement("li");
        row.append(element("span", donor.donorName), element("strong", rupees(donor.amount)));
        return row;
    });
    $("#supporters").replaceChildren(...(rows.length ? rows : [element("li", "Be the first to support.")]));
}

// Step 1: ask the backend to create the donation and a payment order
form.addEventListener("submit", async event => {
    event.preventDefault();
    const error = form.querySelector(".error");
    const button = form.querySelector(".submit");
    error.textContent = "";
    showNotice("");
    button.disabled = true;

    try {
        order = await api("/api/donations", "POST", {
            campaignId: Number(id),
            amount: Number(form.elements.amount.value),
            anonymous: form.elements.anonymous.checked
        });
        if (order.provider !== "mock") throw new Error("Only demo payments are set up.");

        $("#pay-amount").textContent = rupees(order.amount);
        $("#pay-fee").textContent = rupees(order.platformFee);
        $("#pay-net").textContent = rupees(order.netAmount);
        popup.querySelector(".error").textContent = "";
        popup.showModal();
    } catch (problem) {
        error.textContent = problem.message;
    }
    button.disabled = false;
});

// Step 2: the pretend bank answers success or failure
popup.querySelectorAll("[data-outcome]").forEach(button => {
    button.addEventListener("click", async () => {
        const buttons = popup.querySelectorAll("button");
        buttons.forEach(b => b.disabled = true);
        try {
            await api("/api/mock-payments/pay", "POST", {
                razorpayOrderId: order.razorpayOrderId,
                outcome: button.dataset.outcome
            });
            popup.close();
            form.reset();
            await loadCampaign();
            await loadSupporters();
            showNotice(button.dataset.outcome === "SUCCESS"
                ? "Thank you! Your donation was received."
                : "The payment failed. Nothing was added. You can try again.");
        } catch (problem) {
            popup.querySelector(".error").textContent = problem.message;
        }
        buttons.forEach(b => b.disabled = false);
    });
});

$("#cancel-payment").addEventListener("click", () => popup.close());

form.querySelectorAll("[data-amount]").forEach(chip => {
    chip.addEventListener("click", () => form.elements.amount.value = chip.dataset.amount);
});

async function start() {
    try {
        if (!/^\d+$/.test(id)) throw new Error("Campaign not found");
        await loadCampaign();
        await loadSupporters();
    } catch (problem) {
        $("#message").textContent = problem.message;
    }
}

start();
