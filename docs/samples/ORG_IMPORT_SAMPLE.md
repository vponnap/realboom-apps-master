# Org builder import: sample file

`org-import-sample.csv` is a ready-to-use example for **Organization -> Import employees**. It places 12 people into 6 departments with reporting lines. The same file is available from the screen's **Download sample** button.

Written for: whoever sets up an organization (an administrator or operations lead).

## What the import does and does not do

The import **adds or updates people** (employees), puts each one in a department and position, and sets who they report to. It does **not** create departments or positions. Create those first in the **Org builder** (and publish), then import.

## Create this structure first (so the sample file imports cleanly)

| Department code | Name | Parent | Position names it must offer |
|---|---|---|---|
| `EXEC` | Executive | (top level) | Head |
| `TECH` | Technology | EXEC | Head |
| `BACKEND` | Backend | TECH | Lead, Member |
| `FRONTEND` | Frontend | TECH | Lead, Member |
| `SALES` | Sales | EXEC | Head, Member |
| `HR` | Human Resources | EXEC | Head, Member |

Positions come from the department's **position ladder**. Use one ladder that contains `Head`, `Lead` and `Member` for all six departments, or the import reports `POSITION_NOT_IN_LADDER` for the rows that do not match.

## Columns

| Column | Required | Rule |
|---|---|---|
| `employee_code` | yes | Unique in the file and in the organization, up to 100 characters. Re-importing the same code **updates** that person. |
| `full_name` | yes | Up to 200 characters. |
| `department_code` | yes | Must match an existing active department code (case-insensitive). |
| `position_name` | yes | Must exist in that department's ladder (case-insensitive). |
| `email` | no | A valid address. |
| `phone` | no | Optional. |
| `manager_employee_code` | no | The `employee_code` of the person they report to, in this file or already in the organization. Blank leaves the current reporting line alone. A person cannot report to themselves or in a loop. |
| `joined_on` | no | Date as `YYYY-MM-DD`. |

## Steps

1. Create the six departments and the ladder in the Org builder and **Publish**.
2. Open **Organization -> Import employees** and upload `org-import-sample.csv` (CSV, comma separated, first row is the header).
3. Read the report: valid rows, rejected rows and the reason for each. Fix the file and upload again if needed.
4. Press **Confirm** to apply the valid rows. Rows with errors are skipped.
5. Check the Org chart. Use **Org logins** afterwards to give people sign-in accounts.

## Common rejections

| Code | Meaning |
|---|---|
| `DEPARTMENT_UNKNOWN` | No active department has that code. Create it first. |
| `DEPARTMENT_HAS_NO_LADDER` | The department has no position ladder yet. |
| `POSITION_NOT_IN_LADDER` | The department's ladder has no position with that name. |
| `MANAGER_UNKNOWN` | The manager code is neither in this file nor in the organization. |
| `MANAGER_CYCLE` | The reporting lines loop back on themselves. |
| `EMPLOYEE_CODE_DUPLICATE` | The same code appears twice in the file. |
| `EMAIL_INVALID` / `JOINED_ON_INVALID` | Fix the format. |
