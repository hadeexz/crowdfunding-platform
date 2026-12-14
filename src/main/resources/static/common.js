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
    nav.insertBefore(out, lastButton);
}

showAccountInNav();
