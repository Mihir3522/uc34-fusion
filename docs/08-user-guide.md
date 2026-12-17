# 08 · User Guide

Open `http://<server>:9080` and sign in with your Keycloak account.

| You are | Sign in as (demo) | You can |
|---|---|---|
| Equipment Operator | `operator` | See fleet and alerts; **acknowledge** alerts |
| Reliability Engineer | `engineer` | All of the above, plus **resolve** alerts, retrain/activate models |
| Fleet / Plant Manager | `manager` | Fleet, alerts and the comparison page (read-only) |
| Administrator | `admin` | Everything, plus devices and the audit log (API) |

## Signing in and out

1. Open the address. You are taken to the sign-in page.
2. Enter your username and password. If an administrator gave you a temporary password, you are asked to choose a new one (at least 10 characters).
3. After sign-in you land on Fleet health. The menu shows only what your roles allow.
4. You are signed out automatically after 30 minutes without activity.
5. To leave, select **Sign out** in the menu or on My profile.

**Forgotten password:** on the sign-in page select **Forgot Password?**, enter your username or email, and open the link in the email within 5 minutes to choose a new password. If no email arrives, ask an administrator to reset your password. (On the demo deployment the email goes to the demo inbox, see the runbook.)

**Light or dark:** the button at the bottom of the menu switches the theme; the choice is remembered in this browser.

## My profile

Select your name at the bottom of the menu. The page shows your account details, what each of your roles is responsible for and allowed to do, your language, and a link to change your password or set up two-factor sign-in.

## Users and roles (administrator)

- **Add a user:** enter username, email, name and at least one role. A temporary password is shown once; pass it to the user.
- **Change roles:** tick or untick a role in the user's row. The user is signed out and gets the new roles at next sign-in.
- **Reset password / Disable:** per user. You cannot disable yourself or remove your own Administrator role.
- The **Built-in roles and responsibilities** table on the same page describes the four built-in roles.
- **Create a role:** under *Create a role* enter a name (capitals, for example `SHIFT_SUPERVISOR`), a title and tick the permissions it adds: acknowledge alerts, resolve alerts, upload documents, delete documents, view and export the audit trail. Then tick the role for a user in the *Custom roles* column. It applies within 10 seconds, without signing out.
- A custom role only **adds** to the user's built-in role. User management, settings, devices and model training cannot be delegated.
- **Edit / Delete** a custom role in the *Custom roles* table. Deleting it removes its permissions from everyone who held it.
- **Filter** the user list by text, role or status.

## Fleet health (home)

Each tile is one asset. It shows:
- **Health index (0–100):** one number that fuses all of the asset's sensors, compared with what is normal for **this asset in its current mode**.
  - ● Good ≥ 80
  - ▲ Watch 50–80
  - ◆ Critical < 50
  - ○ Stale: no data for 30 s
- **Mode:** idle / load / transit, detected automatically.
- **Open alerts:** the number of open fault episodes.

Click a tile to open the asset.

## Asset page

- **Health index trend:** the last 30 min, 2 h or 12 h. Dashed lines mark 80 and 50.
- **Anomaly score:** how far the current combination of signals is from normal. Above 1.0 means outside the learned normal envelope.
- **What is driving the score now:** each sensor's share of the anomaly score, from the model itself.
- **Latest aligned values:** 10-second median of each sensor after alignment.

## Alerts

One alert = **one fault episode**. The alert:
- opens after the abnormal pattern persists (3 of 5 seconds), so a single spike never alerts;
- **groups** every following abnormal second into the same alert, counted as *grouped windows*;
- **clears by itself** when the asset has been normal for 2 minutes;
- **re-opens** if the same asset relapses within 10 minutes, instead of raising a duplicate;
- carries an **explanation**: the driving sensors with their shares, and a likely cause (for example, *vibration + bearing temperature → bearing wear*).

Actions:
- **Acknowledge** (operator): "I have seen it and someone is on it". Optionally add a note.
- **Resolve** (engineer): "The cause is fixed". Add a resolution note.

Both are recorded in the audit log.

## Threshold vs fusion

- **Hold-out evaluation:** the active model's measured results on 24 h of unseen data across 20 assets. It shows false alarms per asset per day, F1, mode accuracy, detection delay and faults detected by type. The three columns are:
  - today's threshold alarms,
  - tuned thresholds (debounced),
  - fusion.
- **Live system:** the same comparison on what the running system produced in the last 1 / 6 / 24 h. It also shows the alert latency and which sensors cause the threshold alarm flood.

## Models (engineer)

- **Retrain from history:** fits new per-asset, per-mode models, evaluates them on hold-out data, stores them in the model registry and activates them.
- **Activate:** switch back to an earlier version at any time (instant rollback).

## Notifications

Every opened alert appears here once, newest first. If an administrator has configured a webhook, the same message is also sent there (for example to a Teams or Slack channel).

## Reports

Open **Reports**, choose a report, set the filters and select **Run report**.

| Report | Shows | Filters |
|---|---|---|
| Fleet health status | Current health, mode and open alerts per asset | Asset |
| Alert register | Every alert with drivers, latency and who handled it | Period, asset, severity, status |
| Alert summary by asset | Counts, response times, lowest health | Period, asset |
| Alarm load: thresholds against fusion | Daily alarms for each method and the reduction | Period, asset |
| Health trend (hourly) | Average and lowest health per hour | Period, asset |
| Operating mode utilisation | Share of time idle, under load, in transit | Period, asset |
| User activity (audit trail) | Who did what and when (needs the audit permission) | Period |

**Export CSV** downloads exactly the filtered report; **Print / save as PDF** prints the table. *Find in results* narrows the rows on screen only. Periods are whole days in UTC, at most 92 days.

## Filters

Fleet health, Alerts, Notifications, Users, Devices and the audit trail each have a filter bar. Type in **Search** or choose from the lists; the count on the right shows how many rows match; **Clear filters** shows everything again.

## Exports

**Export CSV** on Alerts, Threshold vs fusion and Administration downloads the data shown, for the selected period. Each export is recorded in the audit trail.

## Model approvals (engineer)

A retrained model does not go live by itself:
1. One engineer selects **Request activation** on the new version.
2. A **different** engineer or administrator selects **Approve** (or Reject) under Activation approvals.
3. On approval the model becomes active immediately.

The person who requested, and the person who trained the model, cannot approve it.

## Administration (administrator)

- **Devices:** rotate a device key (the new key is shown once) or disable a device.
- **Audit trail:** the latest actions; Export CSV downloads up to 5,000 entries.
- **Settings and feature flags:** change the alert-policy values and retention days, or switch notifications, exports and integration events on or off. A change applies within 30 seconds and is audited.
- **Background jobs:** see the last runs and start a job with **Run now**.
- **Connectors:** the links to other systems and whether each is on.

## Language

Choose English, हिन्दी or ગુજરાતી at the bottom of the menu. Menus, headings, status labels and main buttons change; alert explanations stay in English.

## Documents

On an asset page, **Documents** lists the files attached to that asset. Operators and engineers can attach a pdf, png, jpg, txt or csv file up to 10 MB; engineers can delete one (API).

## Help

**Help** in the menu shows short step-by-step guidance for the tasks your role allows.
