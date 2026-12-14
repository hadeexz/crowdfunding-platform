// Code for the home page only. Shared pieces live in common.js.

// ===== 1. Live campaigns from our backend =====

// Asks our backend for the campaigns and puts them on the page
async function loadCampaigns() {
    const message = document.getElementById("message");
    try {
        const response = await fetch("/api/campaigns?size=6");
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

// ===== 2. Floating cards: add a second copy so the loop has no gap =====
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

// ===== 3. Sections fade in and numbers count up when you scroll to them =====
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

setUpMarquee();
setUpScrollEffects();
loadCampaigns();
