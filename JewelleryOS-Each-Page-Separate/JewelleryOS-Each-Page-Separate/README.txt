JEWELLERYOS — FRONTEND ONLY (EACH PAGE HAS ITS OWN CSS + JS)

IMPORTANT STRUCTURE
- Every HTML page has its own CSS file in assets/css/ with the same page name.
- Every HTML page has its own JavaScript file in assets/js/ with the same page name.
- Each page CSS contains the complete styles; it does not import common.css.
- Each page JavaScript contains the frontend logic; it does not load app-core.js.
- No backend, API server, or database is included. Data is stored in browser LocalStorage.

PAGES
index.html, dashboard.html, new-sale.html, sales.html, customers.html, products.html,
purchases.html, suppliers.html, repairs.html, custom-orders.html, karigar-jobs.html,
gold-schemes.html, reports.html, settings.html

RUN
1. Extract the ZIP.
2. Open this folder in VS Code.
3. Install the Live Server extension.
4. Right-click index.html and select Open with Live Server.

NOTE
The original JewelleryOS frontend behavior and demo data are retained. Each page's JS is a
standalone copy of the frontend logic with its own page initializer. If you later change a
shared feature, you may need to copy that change into the other page JS files.
