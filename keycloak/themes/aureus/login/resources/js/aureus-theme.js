
(function () {
    "use strict";

    var STORAGE_KEY = "aureus-login-theme";

    function getTheme() {
        try {
            var saved = window.localStorage.getItem(STORAGE_KEY);

            return saved === "dark" || saved === "light"
                ? saved
                : "light";
        } catch (error) {
            return "light";
        }
    }

    function applyTheme(theme) {
        var selected = theme === "dark" ? "dark" : "light";

        document.documentElement.setAttribute(
            "data-aureus-theme",
            selected
        );

        var toggle = document.getElementById(
            "aureus-theme-toggle"
        );

        if (toggle) {
            var isDark = selected === "dark";

            toggle.setAttribute(
                "aria-pressed",
                String(isDark)
            );

            toggle.setAttribute(
                "aria-label",
                isDark
                    ? "Switch to light mode"
                    : "Switch to dark mode"
            );
        }
    }

    function initialise() {
        var toggle = document.getElementById(
            "aureus-theme-toggle"
        );

        if (toggle && toggle.dataset.initialised !== "true") {
            toggle.dataset.initialised = "true";

            toggle.addEventListener("click", function () {
                var current = document.documentElement.getAttribute(
                    "data-aureus-theme"
                );

                var next = current === "dark"
                    ? "light"
                    : "dark";

                applyTheme(next);

                try {
                    window.localStorage.setItem(
                        STORAGE_KEY,
                        next
                    );
                } catch (error) {
                    // Theme remains active for the current page.
                }
            });
        }

        applyTheme(getTheme());
    }

    // Apply the saved theme immediately.
    applyTheme(getTheme());

    if (document.readyState === "loading") {
        document.addEventListener(
            "DOMContentLoaded",
            initialise,
            { once: true }
        );
    } else {
        initialise();
    }
})();
