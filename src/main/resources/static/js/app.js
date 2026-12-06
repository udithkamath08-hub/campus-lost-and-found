document.addEventListener("DOMContentLoaded", function () {
    const sidebar = document.getElementById("portalSidebar");
    const menuBtn = document.getElementById("mobileMenuBtn");
    const backdrop = document.getElementById("sidebarBackdrop");

    function toggleSidebar(open) {
        if (!sidebar) return;
        if (open) {
            sidebar.classList.add("open");
            if (backdrop) backdrop.classList.add("open");
        } else {
            sidebar.classList.remove("open");
            if (backdrop) backdrop.classList.remove("open");
        }
    }

    if (menuBtn) {
        menuBtn.addEventListener("click", function () {
            toggleSidebar(!sidebar.classList.contains("open"));
        });
    }
    if (backdrop) {
        backdrop.addEventListener("click", function () {
            toggleSidebar(false);
        });
    }

    // Image upload validation & preview
    document.querySelectorAll('input[type="file"][data-preview]').forEach(function (input) {
        input.addEventListener("change", function () {
            const previewId = input.getAttribute("data-preview");
            const errorId = input.getAttribute("data-error");
            const previewWrap = document.getElementById(previewId);
            const errorEl = errorId ? document.getElementById(errorId) : null;

            if (errorEl) errorEl.textContent = "";
            if (!input.files || !input.files[0]) {
                if (previewWrap) previewWrap.style.display = "none";
                return;
            }

            const file = input.files[0];
            const allowedTypes = ["image/jpeg", "image/png", "image/webp"];
            const maxSize = 5 * 1024 * 1024;

            if (!allowedTypes.includes(file.type)) {
                if (errorEl) errorEl.textContent = "Only JPG, JPEG, PNG, or WEBP images are allowed.";
                input.value = "";
                if (previewWrap) previewWrap.style.display = "none";
                return;
            }
            if (file.size > maxSize) {
                if (errorEl) errorEl.textContent = "Image must be 5 MB or smaller.";
                input.value = "";
                if (previewWrap) previewWrap.style.display = "none";
                return;
            }

            if (previewWrap) {
                const img = previewWrap.querySelector("img");
                const reader = new FileReader();
                reader.onload = function (e) {
                    if (img) img.src = e.target.result;
                    previewWrap.style.display = "block";
                };
                reader.readAsDataURL(file);
            }
        });
    });

    // Loading indicator on submit forms (reset safely on bfcache pageshow)
    document.querySelectorAll("form[data-loading]").forEach(function (form) {
        form.addEventListener("submit", function () {
            const btn = form.querySelector('button[type="submit"]');
            if (btn && !btn.disabled) {
                btn.setAttribute("data-original-text", btn.textContent);
                btn.textContent = "Processing...";
                btn.disabled = true;
            }
        });
    });

    window.addEventListener("pageshow", function () {
        document.querySelectorAll('form[data-loading] button[type="submit"][data-original-text]').forEach(function (btn) {
            btn.textContent = btn.getAttribute("data-original-text");
            btn.disabled = false;
        });
    });

    // Confirm dialogs for destructive actions
    document.querySelectorAll("[data-confirm]").forEach(function (el) {
        el.addEventListener("click", function (event) {
            const msg = el.getAttribute("data-confirm");
            if (!window.confirm(msg)) {
                event.preventDefault();
            }
        });
    });
});
