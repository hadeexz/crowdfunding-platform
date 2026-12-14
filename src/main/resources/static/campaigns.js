// All campaigns page: search, filters and page numbers

const PAGE_SIZE = 9;
const filters = document.getElementById("filters");
const list = document.getElementById("campaign-list");
const message = document.getElementById("message");
const pager = document.getElementById("pager");

let page = 0;          // the backend counts pages from 0
let latestRequest = 0; // so a slow old answer cannot replace a newer one

// Reads the filters from the address bar, so a search can be shared or refreshed
function readAddress() {
    const params = new URLSearchParams(location.search);
    for (const name of ["q", "category", "status", "sort"]) {
        if (params.has(name)) filters.elements[name].value = params.get(name);
    }
    page = Math.max(0, parseInt(params.get("page"), 10) || 0);
}

// Builds "?q=school&sort=newest..." from the filters
function buildQuery() {
    const params = new URLSearchParams();
    for (const [name, value] of new FormData(filters)) {
        if (value.trim()) params.set(name, value.trim());
    }
    if (page > 0) params.set("page", page);
    return params;
}

async function load() {
    const request = ++latestRequest;
    const params = buildQuery();
    history.replaceState(null, "", "?" + params);
    params.set("size", PAGE_SIZE);
    message.textContent = "Loading campaigns...";

    try {
        const response = await fetch("/api/campaigns?" + params);
        const data = await response.json();
        if (request !== latestRequest) return;
        if (!response.ok) throw new Error(data.error || "Server answered " + response.status);

        list.replaceChildren(...data.content.map(campaignCard));
        message.textContent = data.content.length ? "" : "No campaigns match your search.";

        pager.hidden = data.totalPages <= 1;
        document.getElementById("page-number").textContent =
            "Page " + (data.page + 1) + " of " + data.totalPages;
        document.getElementById("previous").disabled = data.page === 0;
        document.getElementById("next").disabled = data.last;
    } catch (error) {
        if (request !== latestRequest) return;
        list.replaceChildren();
        pager.hidden = true;
        message.textContent = "Could not load campaigns. " + error.message;
    }
}

function startAgain() {
    page = 0;
    load();
}

// Wait until the person stops typing before searching
let timer;
filters.elements.q.addEventListener("input", () => {
    clearTimeout(timer);
    timer = setTimeout(startAgain, 400);
});
filters.querySelectorAll("select").forEach(select => select.addEventListener("change", startAgain));
filters.addEventListener("submit", event => {
    event.preventDefault();
    clearTimeout(timer);
    startAgain();
});

function turnPage(step) {
    page += step;
    load();
    scrollTo({ top: 0, behavior: "smooth" });
}
document.getElementById("previous").addEventListener("click", () => turnPage(-1));
document.getElementById("next").addEventListener("click", () => turnPage(1));

readAddress();
load();
