// Code that every page shares: login memory, calling the backend, top bar.
const SESSION_KEY = "givelives-session";

// Remember who logged in (the token is like an entry wristband)
function saveSession(login) {
    localStorage.setItem(SESSION_KEY, JSON.stringify({
        token: login.accessToken,
        user: login.user,
        expiresAt: Date.now() + login.expiresInSeconds * 1000
    }));
}

// Returns the logged-in session, or null if nobody is logged in or time is over
function getSession() {
    const session = JSON.parse(localStorage.getItem(SESSION_KEY));
    if (session && session.expiresAt > Date.now()) {
        return session;
    }
    localStorage.removeItem(SESSION_KEY);
    return null;
}

function logout() {
    localStorage.removeItem(SESSION_KEY);
    location.href = "index.html";
}

// Calls our backend. Adds the token, and turns errors into readable messages.
async function api(url, method = "GET", body) {
    const headers = {};
    const session = getSession();
    if (session) headers.Authorization = "Bearer " + session.token;
    if (body) headers["Content-Type"] = "application/json";

    const response = await fetch(url, { method, headers, body: body && JSON.stringify(body) });
    const data = await response.json().catch(() => ({}));

    if (!response.ok) {
        const details = data.fieldErrors ? Object.values(data.fieldErrors).join(". ") : "";
        throw new Error(details || data.error || "Something went wrong");
    }
    return data;
}

// Shows "Log in" or "Hi, name + Log out" in the top bar
function showAccountInNav() {
    const nav = document.querySelector("nav");
    if (!nav) return;

    const session = getSession();
    const lastButton = nav.querySelector(".btn");

    if (!session) {
        const link = document.createElement("a");
        link.href = "login.html";
        link.textContent = "Log in";
        nav.insertBefore(link, lastButton);
        return;
    }

            for (const [text, href] of [["My campaigns", "my-campaigns.html"], ["Start campaign", "campaign-form.html"]]) {
            const item = document.createElement("a");
            item.href = href;
            item.textContent = text;
            nav.insertBefore(item, lastButton);
        }

    const name = document.createElement("span");
    name.textContent = "Hi, " + session.user.fullName.split(" ")[0];

    const out = document.createElement("a");
    out.href = "#";
    out.textContent = "Log out";
    out.addEventListener("click", event => {
        event.preventDefault();
        logout();
    });

    nav.insertBefore(name, lastButton);

        if (session.user.accountType === "CREATOR" || session.user.accountType === "ORGANIZATION") {
        const verify = document.createElement("a");
        verify.href = "kyc.html";
        verify.textContent = "Verification";
        nav.insertBefore(verify, lastButton);
    }


        const mine = document.createElement("a");
    mine.href = "my-donations.html";
    mine.textContent = "My donations";
    nav.insertBefore(mine, lastButton);
    nav.insertBefore(out, lastButton);

    if (session.user.role === "ADMIN") {
    const adminLink = document.createElement("a");
    adminLink.href = "admin.html";
    adminLink.textContent = "Admin";
    nav.insertBefore(adminLink, lastButton);
}
}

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

const STATUS_NAMES = {
    ACTIVE: "Live", GOAL_REACHED: "Goal reached", SUCCESSFUL: "Successful",
    FAILED: "Did not reach goal", REFUNDED: "Refunded"
};

// Builds the box for one campaign (used by the home page and the campaigns page)
function campaignCard(c) {
    const card = document.createElement("a");   // the whole card opens the campaign
    card.className = "card";
    card.href = "campaign.html?id=" + c.id;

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

    const running = c.status === "ACTIVE" || c.status === "GOAL_REACHED";
    const status = STATUS_NAMES[c.status] || c.status;

    const body = document.createElement("div");
    body.append(
        element("h3", c.title),
        element("small", "by " + c.creatorName),
        bar,
        element("p", rupees(c.currentAmount) + " raised of " + rupees(c.goalAmount)),
        element("small", running ? status + " · " + c.daysLeft + " days left" : status)
    );
    card.append(body);
    return card;
}

// Opens and closes the menu on phones
function setUpMenu() {
    const button = document.querySelector(".menu-button");
    const nav = document.querySelector("nav");
    if (!button || !nav) return;

    button.addEventListener("click", () => {
        const open = nav.classList.toggle("open");
        button.setAttribute("aria-expanded", open);
    });
    nav.addEventListener("click", () => nav.classList.remove("open"));
}

showAccountInNav();
setUpMenu();
