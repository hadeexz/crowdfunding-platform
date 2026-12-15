// Logic for the login and register pages

// Show / Hide password button
document.querySelector(".show").addEventListener("click", event => {
    const input = document.querySelector('input[name="password"]');
    const hidden = input.type === "password";
    input.type = hidden ? "text" : "password";
    event.target.textContent = hidden ? "Hide" : "Show";
});

// Runs an action when a form is submitted, and shows any error under it
function onSubmit(form, action) {
    form.addEventListener("submit", async event => {
        event.preventDefault();   // stop the browser from reloading the page

        const error = form.querySelector(".error");
        const button = form.querySelector(".submit");
        error.textContent = "";
        button.disabled = true;

        try {
            await action(Object.fromEntries(new FormData(form)), form);
        } catch (problem) {
            error.textContent = problem.message;
        }
        button.disabled = false;
    });
}

// After login, go back to the campaign the person came from.
// Only our own campaign page is allowed, so a link cannot send people elsewhere.
function nextPage() {
    const next = new URLSearchParams(location.search).get("next") || "";
        return /^(campaign\.html\?id=\d+|my-donations\.html)$/.test(next) ? next : "index.html";
}

async function logIn(email, password) {
    saveSession(await api("/api/auth/login", "POST", { email, password }));
    location.href = nextPage();
}

// Replaces the current form with the "enter your code" screen.
// The password stays only in this page's memory, never saved.
function showCodeStep(oldForm, email, password) {
    const form = document.createElement("form");
    form.innerHTML = `
        <h1>Check your email</h1>
        <p class="hint">Enter the 6-digit code we sent to <b></b>. Look in Spam too.</p>
        <label>Verification code
            <input class="code" name="code" inputmode="numeric" autocomplete="one-time-code"
                   pattern="[0-9]{6}" maxlength="6" required>
        </label>
        <p class="error" role="alert"></p>
        <button class="submit">Verify email</button>
        <p class="switch">No code? <button type="button" class="resend">Send again</button></p>`;
    form.querySelector("b").textContent = email;
    oldForm.replaceWith(form);
    form.querySelector(".code").focus();

    onSubmit(form, async ({ code }) => {
        await api("/api/auth/verify-email", "POST", { email, password, code });
        await logIn(email, password);
    });

    // "Send again" waits 60 seconds, the same rule as the backend
    const resend = form.querySelector(".resend");
    function wait(seconds) {
        resend.disabled = seconds > 0;
        resend.textContent = seconds > 0 ? "Send again in " + seconds + "s" : "Send again";
        if (seconds > 0) setTimeout(() => wait(seconds - 1), 1000);
    }
    wait(60);

    resend.addEventListener("click", async () => {
        const error = form.querySelector(".error");
        try {
            await api("/api/auth/resend-code", "POST", { email });
            error.textContent = "";
            wait(60);
        } catch (problem) {
            error.textContent = problem.message;
        }
    });
}

const loginForm = document.getElementById("login-form");
if (loginForm) {
    onSubmit(loginForm, async ({ email, password }, form) => {
        try {
            await logIn(email, password);
        } catch (problem) {
            if (!problem.message.includes("verify your email")) throw problem;
            await api("/api/auth/resend-code", "POST", { email });
            showCodeStep(form, email, password);
        }
    });
}

// ===== Forgot password popup (login page) =====
function setUpForgotPassword(loginForm) {
    const link = document.createElement("button");
    link.type = "button";
    link.className = "forgot";
    link.textContent = "Forgot password?";
    loginForm.querySelector(".error").before(link);

    const popup = document.createElement("dialog");
    popup.className = "popup";
    popup.innerHTML = `
        <button type="button" class="close" aria-label="Close">×</button>
        <form class="step-email">
            <h2>Reset password</h2>
            <p class="hint">We will email you a 6-digit code.</p>
            <label>Email <input type="email" name="email" autocomplete="email" required></label>
            <p class="error" role="alert"></p>
            <button class="submit">Send code</button>
        </form>
        <form class="step-reset" hidden>
            <h2>New password</h2>
            <p class="hint">If an account exists, a code is on its way. Check Spam too.</p>
            <label>Code
                <input class="code" name="code" inputmode="numeric" autocomplete="one-time-code"
                       pattern="[0-9]{6}" maxlength="6" required>
            </label>
            <label>New password (8 characters or more)
                <input type="password" name="newPassword" autocomplete="new-password"
                       minlength="8" maxlength="72" required>
            </label>
            <p class="error" role="alert"></p>
            <button class="submit">Change password</button>
            <p class="switch">No code? <button type="button" class="resend">Send again</button></p>
        </form>`;
    document.body.append(popup);

    const emailStep = popup.querySelector(".step-email");
    const resetStep = popup.querySelector(".step-reset");
    let email = "";

    link.addEventListener("click", () => {
        emailStep.reset();
        resetStep.reset();
        popup.querySelectorAll(".error").forEach(e => e.textContent = "");
        emailStep.hidden = false;
        resetStep.hidden = true;
        emailStep.elements.email.value = loginForm.elements.email.value;
        popup.showModal();
    });
    popup.querySelector(".close").addEventListener("click", () => popup.close());

    onSubmit(emailStep, async data => {
        await api("/api/auth/forgot-password", "POST", data);
        email = data.email;
        emailStep.hidden = true;
        resetStep.hidden = false;
    });

    onSubmit(resetStep, async ({ code, newPassword }) => {
        await api("/api/auth/reset-password", "POST", { email, code, newPassword });
        await logIn(email, newPassword);
    });

    popup.querySelector(".resend").addEventListener("click", async () => {
        const error = resetStep.querySelector(".error");
        try {
            await api("/api/auth/forgot-password", "POST", { email });
            error.textContent = "You can get one new code per minute. Check your inbox.";
        } catch (problem) {
            error.textContent = problem.message;
        }
    });
}
if (loginForm) setUpForgotPassword(loginForm);

const registerForm = document.getElementById("register-form");
if (registerForm) {
    onSubmit(registerForm, async (data, form) => {
        await api("/api/auth/register", "POST", data);
        showCodeStep(form, data.email, data.password);
    });
}

// register.html?type=CREATOR pre-selects "Creator"
const type = new URLSearchParams(location.search).get("type");
const choice = [...document.querySelectorAll('input[name="accountType"]')].find(r => r.value === type);
if (choice) choice.checked = true;
