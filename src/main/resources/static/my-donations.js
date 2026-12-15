// My donations page (login needed)

const PAGE_SIZE = 10;
const list = document.getElementById("donation-list");
const message = document.getElementById("message");
const pager = document.getElementById("pager");
const STATUS_LABELS = { COMPLETED: "Completed", PENDING: "Pending", FAILED: "Failed", REFUNDED: "Refunded" };

let status = "";
let page = 0;
let latestRequest = 0;   // a slow old answer must not replace a newer one

if (!getSession()) {
    location.href = "login.html?next=" + encodeURIComponent("my-donations.html");
}

function donationRow(d) {
    const row = document.createElement("li");
    row.className = "donation";

    const title = document.createElement("h3");
    const link = element("a", d.campaignTitle);
    link.href = "campaign.html?id=" + d.campaignId;
    title.append(link, element("span", STATUS_LABELS[d.status] || d.status));
    title.lastChild.className = "badge " + d.status;

    const when = new Date(d.createdAt + "Z").toLocaleDateString("en-IN",
        { day: "numeric", month: "short", year: "numeric" });

    row.append(
        title,
        element("div", rupees(d.amount)),
        element("small", when + (d.anonymous ? " · anonymous" : "")));
    row.lastChild.previousSibling.className = "amount";
    if (d.note) row.append(element("p", d.note));
    if (d.note) row.lastChild.className = "note";
    return row;
}

async function load() {
    const request = ++latestRequest;
    message.textContent = "Loading your donations...";
    const params = new URLSearchParams({ page, size: PAGE_SIZE });
    if (status) params.set("status", status);

    try {
        const data = await api("/api/donations/my?" + params);
        if (request !== latestRequest) return;

        list.replaceChildren(...data.content.map(donationRow));
        message.textContent = "";
        if (!data.content.length) {
            message.textContent = status ? "No donations with this status." : "You have not donated yet.";
            if (!status) {
                const link = element("a", " Find a campaign");
                link.href = "campaigns.html";
                message.append(link);
            }
        }
        pager.hidden = data.totalPages <= 1;
        document.getElementById("page-number").textContent = "Page " + (data.page + 1) + " of " + data.totalPages;
        document.getElementById("previous").disabled = data.page === 0;
        document.getElementById("next").disabled = data.last;
    } catch (problem) {
        if (request !== latestRequest) return;
        list.replaceChildren();
        pager.hidden = true;
        message.textContent = "Could not load your donations. " + problem.message;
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
