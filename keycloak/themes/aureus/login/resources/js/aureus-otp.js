
(function () {
    "use strict";

    var OTP_LENGTH = 6;

    var SELECTOR = [
        'input[name="otp"]',
        'input[name="totp"]',
        'input[id="otp"]',
        'input[id="totp"]'
    ].join(",");

    function digitsOnly(value) {
        return String(value || "")
            .replace(/[^0-9]/g, "")
            .slice(0, OTP_LENGTH);
    }

    function createOtpInput(input) {
        if (!input || input.dataset.aureusOtpEnhanced === "true") {
            return;
        }

        var originalParent = input.parentNode;

        if (!originalParent) {
            return;
        }

        input.dataset.aureusOtpEnhanced = "true";
        input.type = "text";

        input.setAttribute("inputmode", "numeric");
        input.setAttribute("pattern", "[0-9]{6}");
        input.setAttribute("maxlength", String(OTP_LENGTH));
        input.setAttribute("autocomplete", "one-time-code");
        input.setAttribute("autocapitalize", "off");
        input.setAttribute("spellcheck", "false");
        input.setAttribute(
            "aria-label",
            "Six-digit authentication code"
        );

        var shell = input.closest(".aureus-field-shell");

        if (shell) {
            shell.classList.add("aureus-otp-shell");
        }

        originalParent.classList.add("aureus-otp-input-host");

        var wrapper = document.createElement("div");
        wrapper.className = "aureus-otp-control";
        wrapper.setAttribute("role", "group");
        wrapper.setAttribute(
            "aria-label",
            "Six-digit authentication code"
        );

        var slots = document.createElement("div");
        slots.className = "aureus-otp-slots";
        slots.setAttribute("aria-hidden", "true");

        for (var i = 0; i < OTP_LENGTH; i++) {
            var slot = document.createElement("span");
            slot.className = "aureus-otp-slot";
            slot.dataset.index = String(i);

            var digit = document.createElement("span");
            digit.className = "aureus-otp-digit";

            slot.appendChild(digit);
            slots.appendChild(slot);
        }

        originalParent.insertBefore(wrapper, input);
        wrapper.appendChild(slots);
        wrapper.appendChild(input);

        input.classList.add("aureus-otp-native-input");

        function render() {
            var value = digitsOnly(input.value);

            if (input.value !== value) {
                input.value = value;
            }

            var activeIndex = Math.min(
                value.length,
                OTP_LENGTH - 1
            );

            var focused = document.activeElement === input;

            Array.prototype.forEach.call(
                slots.children,
                function (slot, index) {
                    var digitNode = slot.querySelector(
                        ".aureus-otp-digit"
                    );

                    digitNode.textContent = value.charAt(index) || "";

                    slot.classList.toggle(
                        "is-filled",
                        index < value.length
                    );

                    slot.classList.toggle(
                        "is-active",
                        focused &&
                        index === activeIndex &&
                        value.length < OTP_LENGTH
                    );
                }
            );

            wrapper.classList.toggle("is-focused", focused);
            wrapper.classList.toggle(
                "is-complete",
                value.length === OTP_LENGTH
            );
        }

        function moveCaretToEnd() {
            try {
                var end = input.value.length;
                input.setSelectionRange(end, end);
            } catch (error) {
                // Some browsers do not support text selection here.
            }
        }

        input.addEventListener("input", function () {
            var cleaned = digitsOnly(input.value);

            if (input.value !== cleaned) {
                input.value = cleaned;
            }

            render();
        });

        input.addEventListener("focus", function () {
            render();
            moveCaretToEnd();
        });

        input.addEventListener("click", function () {
            moveCaretToEnd();
            render();
        });

        input.addEventListener("keyup", render);
        input.addEventListener("blur", render);

        input.addEventListener("paste", function (event) {
            var clipboard =
                event.clipboardData || window.clipboardData;

            if (!clipboard) {
                return;
            }

            var pasted = digitsOnly(
                clipboard.getData("text")
            );

            if (!pasted) {
                return;
            }

            event.preventDefault();
            input.value = pasted;

            input.dispatchEvent(
                new Event("input", { bubbles: true })
            );
        });

        if (input.form) {
            input.form.addEventListener("reset", function () {
                window.setTimeout(render, 0);
            });
        }

        render();
    }

    function initialise() {
        document.querySelectorAll(SELECTOR).forEach(
            createOtpInput
        );
    }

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
