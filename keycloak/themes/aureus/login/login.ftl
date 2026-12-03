<#import "template.ftl" as layout>
<#import "field.ftl" as field>
<#import "buttons.ftl" as buttons>
<#import "social-providers.ftl" as identityProviders>
<#import "passkeys.ftl" as passkeys>

<@layout.registrationLayout
    displayMessage=!messagesPerField.existsError('username','password')
    displayInfo=true
    ; section>

    <#if section = "header">
        <#-- The custom heading is rendered in the form section below. -->

    <#elseif section = "form">

        <a href="http://localhost:3000/" class="aureus-back-link">
            <span aria-hidden="true">
                <svg viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
                    <path d="M19 12H5"></path>
                    <path d="m12 19-7-7 7-7"></path>
                </svg>
            </span>
            <span>Back to home</span>
        </a>

        <h1 class="aureus-login-heading">
            <span class="aureus-heading-accent" aria-hidden="true"></span>
            Welcome back.
        </h1>

        <div class="aureus-login-intro">
            <p>Sign in to access your Aureus banking experience.</p>
        </div>

        <div class="aureus-theme-control">
            <button
                type="button"
                id="aureus-theme-toggle"
                class="aureus-theme-toggle"
                aria-label="Switch to dark mode"
                aria-pressed="false">
                <span class="aureus-theme-icon aureus-sun" aria-hidden="true">
                    <svg viewBox="0 0 24 24">
                        <circle cx="12" cy="12" r="4"></circle>
                        <path d="M12 2v2"></path>
                        <path d="M12 20v2"></path>
                        <path d="m4.93 4.93 1.42 1.42"></path>
                        <path d="m17.65 17.65 1.42 1.42"></path>
                        <path d="M2 12h2"></path>
                        <path d="M20 12h2"></path>
                        <path d="m6.35 17.65-1.42 1.42"></path>
                        <path d="m19.07 4.93-1.42 1.42"></path>
                    </svg>
                </span>
                <span class="aureus-theme-icon aureus-moon" aria-hidden="true">
                    <svg viewBox="0 0 24 24">
                        <path d="M20.5 14.2A8.5 8.5 0 0 1 9.8 3.5 8.5 8.5 0 1 0 20.5 14.2Z"></path>
                    </svg>
                </span>
            </button>
        </div>

        <#if realm.password>
            <form
                id="kc-form-login"
                class="${properties.kcFormClass!} aureus-login-form"
                onsubmit="login.disabled = true; return true;"
                action="${url.loginAction}"
                method="post"
                novalidate="novalidate">

                <#if !usernameHidden??>
                    <#assign usernameLabel>
                        <#if !realm.loginWithEmailAllowed>
                            ${msg("username")}
                        <#elseif !realm.registrationEmailAsUsername>
                            ${msg("Email address")}
                        <#else>
                            ${msg("email")}
                        </#if>
                    </#assign>

                    <@field.input
                        name="username"
                        label=usernameLabel
                        error=messagesPerField.getFirstError('username','password')
                        autofocus=true
                        autocomplete="${(enableWebAuthnConditionalUI?has_content)?then('username webauthn', 'username')}"
                        value=login.username!'' />

                    <@field.password
                        name="password"
                        label=msg("password")
                        error=""
                        forgotPassword=realm.resetPasswordAllowed
                        autofocus=usernameHidden??
                        autocomplete="current-password">
                        <#if realm.rememberMe>
                            <@field.checkbox
                                name="rememberMe"
                                label=msg("rememberMe")
                                value=login.rememberMe?? />
                        </#if>
                    </@field.password>
                <#else>
                    <@field.password
                        name="password"
                        label=msg("password")
                        forgotPassword=realm.resetPasswordAllowed
                        autofocus=usernameHidden??
                        autocomplete="current-password">
                        <#if realm.rememberMe>
                            <@field.checkbox
                                name="rememberMe"
                                label=msg("rememberMe")
                                value=login.rememberMe?? />
                        </#if>
                    </@field.password>
                </#if>

                <input
                    type="hidden"
                    id="id-hidden-input"
                    name="credentialId"
                    <#if auth.selectedCredential?has_content>
                        value="${auth.selectedCredential}"
                    </#if>
                />

                <@buttons.loginButton />
            </form>
        </#if>

        <@passkeys.conditionalUIData />

    <#elseif section = "socialProviders">
        <#if realm.password && social.providers?? && social.providers?has_content>
            <@identityProviders.show social=social />
        </#if>

    <#elseif section = "info">
        <div class="aureus-register-section">
            <div class="aureus-register-divider">
                <span></span>
                <p>NEW TO AUREUS?</p>
                <span></span>
            </div>
            <a href="http://localhost:3000/register" class="aureus-register-button">
                Create an account
            </a>
        </div>
        <p class="aureus-security-note">
            Your banking security matters. Never share your password or verification codes with anyone.
        </p>
    </#if>

</@layout.registrationLayout>
