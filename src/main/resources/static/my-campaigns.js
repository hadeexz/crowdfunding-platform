// My campaigns page (login needed)

const PAGE_SIZE = 10;
const list = document.getElementById("mine");
const message = document.getElementById("message");
const pager = document.getElementById("pager");

let status = "";
let page = 0;
let latestRequest = 0;   // a slow old answer must not replace a newer one

if (!getSession()) {
    location.href = "login.html?next=" + encodeURIComponent("my-campaigns.html");
}

const LABELS = { ...STATUS_NAMES, SUSPENDED: "Suspended" };

function row(c) {
    const item = document.createElement("li");
    item.className = "donation";

    const title = document.createElement("h3");
    const link = element("a", c.title);
    link.href = "campaign.html?id=" + c.id;
    const badge = element("span", LABELS[c.status] || c.status);
    badge.className = "badge " + (c.status === "FAILED" || c.status === "SUSPENDED" ? "FAILED" : c.status === "ACTIVE" ? "" : "REFUNDED");
    title.append(link, badge);

    const amount = element("div", rupees(c.currentAmount));
    amount.className = "amount";

    const running = c.status === "ACTIVE" || c.status === "GOAL_REACHED";
    item.append(
        title, amount,
        element("small", "Goal " + rupees(c.goalAmount) + " · " + Math.round(c.progressPercent) + "%"
            + (running ? " · " + c.daysLeft + " days left" : "")));

    if (running) {
        const actions = document.createElement("div");
        actions.className = "item-actions";
        const edit = element("a", "Edit");
        edit.href = "campaign-form.html?id=" + c.id;
        actions.append(edit);
        item.append(actions);
    }
    return item;
}

async function load() {
    const request = ++latestRequest;
    message.textContent = "Loading your campaigns...";
    const params = new URLSearchParams({ page, size: PAGE_SIZE });
    if (status) params.set("status", status);

    try {
        const data = await api("/api/campaigns/my?" + params);
        if (request !== latestRequest) return;

        list.replaceChildren(...data.content.map(row));
        message.textContent = data.content.length ? ""
            : status ? "No campaigns with this status." : "You have not started a campaign yet.";
        pager.hidden = data.totalPages <= 1;
        document.getElementById("page-number").textContent = "Page " + (data.page + 1) + " of " + data.totalPages;
        document.getElementById("previous").disabled = data.page === 0;
        document.getElementById("next").disabled = data.last;
    } catch (problem) {
        if (request !== latestRequest) return;
        list.replaceChildren();
        pager.hidden = true;
        message.textContent = "Could not load your campaigns. " + problem.message;
    }
}

document.getElementById("tabs").addEventListener("click", event => {
    const tab = event.target.closest("button");
    if (!tab) return;
    document.querySelectorAll("#tabs button").forEach(b => b.classList.toggle("on", b === tab));
    status = tab.dataset.status;
    page = 0;
    load();
});

function turnPage(step) {
    page += step;
    load();
    scrollTo({ top: 0, behavior: "smooth" });
}
document.getElementById("previous").addEventListener("click", () => turnPage(-1));
document.getElementById("next").addEventListener("click", () => turnPage(1));

if (getSession()) load();
