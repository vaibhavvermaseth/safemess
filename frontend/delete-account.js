(() => {
  const form = document.getElementById("deleteForm");
  const statusMsg = document.getElementById("statusMsg");
  const submitBtn = document.getElementById("submitBtn");
  if (!form || !statusMsg || !submitBtn) return;

  form.addEventListener("submit", async (e) => {
    e.preventDefault();
    statusMsg.className = "status";
    statusMsg.textContent = "";
    const rawUser = document.getElementById("handleInput").value.trim().replace(/^@+/, "").toLowerCase();
    const password = document.getElementById("pwInput").value;
    if (!rawUser || !password) return;
    if (!window.confirm(`Permanently delete @${rawUser} and all messages? This cannot be undone.`)) return;

    submitBtn.disabled = true;
    try {
      const loginRes = await fetch("/api/login", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ username: rawUser, password }),
      });
      const loginData = await loginRes.json().catch(() => ({}));
      if (!loginRes.ok || !loginData.token) {
        throw new Error(loginData.detail || "Invalid @username or password");
      }
      const delRes = await fetch("/api/profile/delete-account", {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          Authorization: "Bearer " + loginData.token,
        },
        body: JSON.stringify({ password }),
      });
      const delData = await delRes.json().catch(() => ({}));
      if (!delRes.ok) {
        throw new Error(delData.detail || "Could not delete account");
      }
      form.reset();
      statusMsg.className = "status ok";
      statusMsg.textContent = `Account @${rawUser} and all associated records have been permanently deleted.`;
    } catch (err) {
      statusMsg.className = "status err";
      statusMsg.textContent = err.message || "Request failed";
    } finally {
      submitBtn.disabled = false;
    }
  });
})();
