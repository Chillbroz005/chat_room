# Husky launch compliance

Husky Support is the supplied public contact. The policies are drafts while the operator's accountable legal identity, the named Grievance Officer, the designated child safety contact, and the effective date are unconfirmed. An individual can be the operator. A business entity was not identified. Confirm what contact address the applicable law and Play Console disclosures require before release.

## Publish and test the public policies

Deploy the legal directory to the same HTTPS origin as Husky. Verify that these URLs open without login, including on a phone that has never installed the app.

| Purpose | URL path |
| --- | --- |
| Privacy policy | /legal/privacy.html |
| Terms and community rules | /legal/terms.html |
| Child safety standards | /legal/child-safety.html |
| Grievance and reporting information | /legal/grievances.html |
| External account deletion request | /legal/delete-account.html |

Complete the operator and contact data in legal/contacts.json and set the effective date once they are verified. Bump the policy version after a material change so Android prompts existing accounts to accept the updated terms before accessing chat. Ensure the public web experience presents the same rules and acceptance before posting.

## Google Play

- Test the Android policy acceptance step, message action to report abuse, blocking, and the account deletion path. The Android block uses the sender identifier available from the API on the current phone. Review the effects of session changes and verify whether a service-wide block is needed for the release.
- Send test abuse and deletion requests through the current Support address, verify that a person receives them, and track each case to completion. The app opens the email composer. Support processes requests manually and needs access to an authorised way to verify, remove, and confirm affected account data. An email draft is neither a submitted report nor a completed deletion.
- Enter the live privacy policy and account deletion URLs in Play Console. Complete Data safety and the content rating, app access, and child safety sections based on the released build. Provide reusable review access for restricted features. Set the only target age group to **18 and over** and enable **Restrict minor access** for this adults-only chat app. The APK relies on the usage terms for eligibility. A sideloaded APK cannot apply Play Store download restrictions, and the app does not verify age independently.
- Check the Data safety form against the signed Android build and the deployed service. Account data includes email and username. Messages and shared content go to Husky's Cloudflare API. Room interaction and abuse-prevention records include identifiers and activity. Confirm exact purposes and provider flows, whether Telegram and links are enabled, and which transfers count as sharing under Play definitions. D1 messages are readable by the service and should not be declared end-to-end encrypted.
- Use the child safety contact to route urgent reports. Confirm a staffed procedure for identifying, restricting, preserving evidence for, and reporting confirmed abuse to the competent authority under applicable law. Keep sensitive evidence out of routine support email.

[Google Play Developer Program Policies](https://support.google.com/googleplay/android-developer/answer/18977446) · [Account deletion](https://support.google.com/googleplay/android-developer/answer/13327111) · [Data safety](https://support.google.com/googleplay/android-developer/answer/10787469)

## India and Tamil Nadu

- Confirm Husky's classification and requirements under the central Information Technology Act, the current intermediary rules, and the applicable privacy laws. Confirm how to provide policy and consent information in users' chosen Eighth Schedule languages where required, including Tamil. The draft documents are currently in English.
- Appoint the applicable contacts and document who handles complaints, lawful orders, appeals, incident response, and verified data requests. Record receipt, classification, deadlines, evidence handling, action and communications. For applicable intermediary grievances, follow the 24-hour acknowledgement and seven-day ordinary resolution deadlines, and the expedited deadlines for relevant complaints and lawful orders.
- Reconcile account deletion with any applicable 180-day statutory registration and removed-content preservation duties. Build and test restricted legal-hold storage, an auditable manual or automated purge, and restoration procedures that reapply verified deletions. The existing room-expiry cleanup runs on API requests. Confirm the actual D1 recovery tier, any external backups, and third-party retention before publishing exact periods.
- Review the 2011 SPDI rules and the phased DPDP Act and Rules requirements, including data notices, lawful processing, access and erasure requests, security safeguards, and obligations for children if applicable. Most core DPDP provisions are scheduled for May 2027 under the commencement notice. Verify applicable CERT-In reporting, contact and Indian ICT log requirements. Treat system security logs separately from chat content.
- The Tamil Nadu Data Policy concerns state public data, and the state online gaming rules cover games and gambling. Confirm any state obligations tied to the real operator or to functionality added later. Get an India-specific review of the final service and operating procedures before making a compliance claim.

[Central IT Act](https://www.indiacode.nic.in/indiacode/handle/123456789/1999) · [Current intermediary rules](https://www.meity.gov.in/documents/act-and-policies/information-technology-intermediary-guidelines-and-digital-media-ethics-code-rules-2021-it-rules-2021-IjM5QjMtQWa) · [DPDP commencement](https://www.meity.gov.in/static/uploads/2025/11/c56ceae6c383460ca69577428d36828b.pdf) · [CERT-In directions](https://www.cert-in.org.in/Directions70B.jsp) · [Tamil Nadu IT policies](https://it.tn.gov.in/ar/it_policies_acts_and_rules)
