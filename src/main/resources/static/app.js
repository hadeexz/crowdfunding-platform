// ===== 1. Live campaigns from our backend =====

// Formats a number as Indian rupees, for example ₹1,50,000
function rupees(amount) {
    return "₹" + Number(amount).toLocaleString("en-IN");
}

// Creates one HTML element with text inside it.
// textContent shows user text as plain text, so nobody can inject a script.
function element(tag, text) {
    const el = document.createElement(tag);
    el.textContent = text;
    return el;
}

// Builds the box for one campaign
function campaignCard(c) {
    const card = document.createElement("article");
    card.className = "card";

    if (c.imageUrl) {
        const image = document.createElement("img");
        image.src = c.imageUrl;
        image.alt = "";
        image.onerror = () => image.remove();   // hide a broken picture
        card.append(image);
    }

    const bar = document.createElement("progress");
    bar.max = 100;
    bar.value = c.progressPercent;

    const body = document.createElement("div");
    body.append(
        element("h3", c.title),
        element("small", "by " + c.creatorName),
        bar,
        element("p", rupees(c.currentAmount) + " raised of " + rupees(c.goalAmount)),
        element("small", c.status + " · " + c.daysLeft + " days left")
    );
    card.append(body);
    return card;
}

// Asks our backend for the campaigns and puts them on the page
async function loadCampaigns() {
    const message = document.getElementById("message");
    try {
        const response = await fetch("/api/campaigns");
        if (!response.ok) {
            throw new Error("Server answered " + response.status);
        }
        const page = await response.json();

        if (page.content.length === 0) {
            message.textContent = "No campaigns yet. Yours could be the first.";
            return;
        }
        message.textContent = "";
        document.getElementById("campaign-list").append(...page.content.map(campaignCard));
    } catch (error) {
        message.textContent = "Could not load campaigns. " + error.message;
    }
}

// ===== 2. Menu button on phones =====
function setUpMenu() {
    const button = document.querySelector(".menu-button");
    const nav = document.querySelector("nav");

    button.addEventListener("click", () => {
        const open = nav.classList.toggle("open");
        button.setAttribute("aria-expanded", open);
    });
    nav.addEventListener("click", () => nav.classList.remove("open"));
}

// ===== 3. Floating cards: add a second copy so the loop has no gap =====
function setUpMarquee() {
    const track = document.querySelector(".track");
    [...track.children].forEach(card => {
        const copy = card.cloneNode(true);
        copy.setAttribute("aria-hidden", "true");
        const image = copy.querySelector("img");
        if (image) image.onerror = () => image.remove();
        track.append(copy);
    });
}

// ===== 4. Sections fade in and numbers count up when you scroll to them =====
function countUp(number) {
    const target = Number(number.dataset.count);
    const start = performance.now();

    function step(now) {
        const done = Math.min((now - start) / 1500, 1);
        number.textContent = Math.round(target * done) + number.dataset.suffix;
        if (done < 1) requestAnimationFrame(step);
    }
    requestAnimationFrame(step);
}

function setUpScrollEffects() {
    if (matchMedia("(prefers-reduced-motion: reduce)").matches) return;

    const watcher = new IntersectionObserver(entries => {
        entries.filter(entry => entry.isIntersecting).forEach(entry => {
            entry.target.classList.remove("waiting");
            entry.target.querySelectorAll("[data-count]").forEach(countUp);
            watcher.unobserve(entry.target);
        });
    }, { threshold: 0.2 });

    document.querySelectorAll(".reveal").forEach(section => {
        section.classList.add("waiting");
        watcher.observe(section);
    });
}

setUpMenu();
setUpMarquee();
setUpScrollEffects();
loadCampaigns();
