"use strict";

async function showContacts() {
  const response = await fetch("contacts.json", { cache: "no-cache" });
  if (!response.ok) return;
  const contacts = await response.json();
  const status = document.querySelector("[data-status]");
  const target = document.querySelector("[data-contacts]");
  if (!target) return;

  const lines = [
    ["Service", contacts.serviceName],
    ["Operator", contacts.legalOperatorName],
    ["Correspondence address", contacts.correspondenceAddress],
    ["Grievance Officer", contacts.grievanceOfficer],
    ["Child safety point of contact", contacts.childSafetyContact]
  ];
  const list = document.createElement("dl");
  for (const [label, value] of lines) {
    if (!value) continue;
    const term = document.createElement("dt");
    const detail = document.createElement("dd");
    term.textContent = label;
    detail.textContent = value;
    list.append(term, detail);
  }
  target.append(list);

  const email = contacts.supportEmail;
  const hasEmail = typeof email === "string" && /^[a-z0-9._+-]+@[a-z0-9.-]+\.[a-z]{2,}$/i.test(email);
  if (hasEmail) {
    const link = document.createElement("a");
    const subject = target.dataset.subject;
    link.href = "mailto:" + email + (subject ? "?subject=" + encodeURIComponent(subject) : "");
    link.textContent = (contacts.supportName || "Support") + " · " + email;
    target.append(link);
  }
  const complete = [contacts.legalOperatorName, contacts.grievanceOfficer, contacts.childSafetyContact]
    .every(value => typeof value === "string" && value.trim());
  if (status && hasEmail && complete &&
      /^\d{4}-\d{2}-\d{2}$/.test(contacts.effectiveDate)) {
    status.textContent = "Effective " + contacts.effectiveDate;
  }
}

showContacts().catch(() => {
  // Keep the draft notice and static contact guidance visible.
});
