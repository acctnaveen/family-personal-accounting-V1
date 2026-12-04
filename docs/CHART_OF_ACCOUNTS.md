# Indian Personal and Family Chart of Accounts

The app seeds this chart into Room. It is designed for household and personal finance, not business bookkeeping. Group ledgers organise the chart and cannot be selected for posting; create individual bank, cash, card, loan or category ledgers below the relevant group.

All amounts are stored in paise and displayed in INR.

## 1. Assets (1000)

- **Current and Liquid Assets (1001)**
  - Cash in Hand (1010)
  - Savings Bank Accounts (1020)
  - Current Bank Accounts (1030)
  - UPI and Wallet Balances (1040)
  - Security Deposits (1110)
  - Money Receivable (1120)
- **Investments and Deposits (1002)**
  - Fixed Deposits and RD (1050)
  - Mutual Funds (1060)
  - Shares and Securities (1070)
- **Property and Personal Assets (1003)**
  - Gold and Jewellery (1080)
  - Land and Property (1090)
  - Vehicles (1100)
  - Other Assets (1130)

## 2. Liabilities (2000)

- **Current Liabilities (2001)**
  - Credit Card Outstanding (2010)
  - Money Borrowed (2060)
  - Bills and Utilities Payable (2070)
  - Other Liabilities (2080)
- **Long-term Loans (2002)**
  - Home Loan (2020)
  - Vehicle Loan (2030)
  - Personal Loan (2040)
  - Education Loan (2050)

Create a separate posting ledger for each bank account, credit card, lender or borrowing. Select the appropriate category as its parent, even when that category has no children yet. Examples:

- Assets > Current and Liquid Assets > Savings Bank Accounts > PNB Savings XXXX1234
- Liabilities > Current Liabilities > Credit Card Outstanding > HDFC Credit Card XXXX5678
- Liabilities > Long-term Loans > Personal Loan > Muthoot Finance Personal Loan

The chart supports up to four levels: root group, subgroup, account category and actual posting ledger. Group/subgroup rows are organisational only; only active leaf ledgers accept vouchers. Parent and child account types must match. Circular hierarchies, orphan parents and moving a ledger with posted history are blocked.

## 3. Equity and Capital (3000)

- Personal Capital (3010)
- Opening Balance Equity (3020)
- Retained Surplus (3030)

## 4. Income (4000)

- **Employment Income (4001):** Salary (4010), Bonus and Incentives (4020)
- **Professional Income (4002):** Professional and Freelance Income (4030)
- **Property and Investment Income (4003):** Rental Income (4040), Interest Received (4050), Dividend Received (4060)
- **Other and Miscellaneous Income (4004):** Cashback and Rewards (4070), Gifts Received (4080), Other Income (4090)

## 5. Expenses (5000)

- **Home and Utilities (5001):** Groceries and Daily Needs (5010), House Rent (5020), Electricity (5030), Water and Gas (5040), Mobile and Internet (5050), Household and Repairs (5110)
- **Transport and Vehicle (5002):** Fuel and Transport (5060), Vehicle Maintenance (5070)
- **Health and Education (5003):** Medical and Healthcare (5080), Health and Life Insurance (5090), Education and School Fees (5100)
- **Lifestyle and Family (5004):** Dining and Food Delivery (5120), Shopping and Clothing (5130), Personal Care (5140), Subscriptions and Apps (5150), Entertainment (5160), Travel and Holidays (5170), Family Support (5180), Gifts and Donations (5220)
- **Financial and Other Expenses (5005):** Bank Charges (5190), Loan Interest (5200), Taxes and Government Fees (5210), Miscellaneous Expenses (5230)

## Posting examples

| Activity | Debit | Credit |
|---|---|---|
| Salary received | Bank / Cash | Salary Income |
| Cash or bank expense | Expense Category | Bank / Cash |
| Expense paid by credit card | Expense Category | Credit Card Liability |
| Transfer between own accounts | Destination Bank / Wallet | Source Bank / Wallet |
| Credit card bill payment | Credit Card Liability | Bank |
| Loan received | Bank | Loan Liability |
| EMI payment | Loan Principal Liability + Loan Interest Expense | Bank |
| Asset purchased | Asset Ledger | Bank / Cash / Loan |
| Investment purchased | Investment Ledger | Bank |

Every posted voucher must have equal debit and credit totals. Transfers and credit-card bill payments must not be counted as fresh income or expenses. For an EMI, split principal and interest into separate debit lines so loan outstanding and expense reports remain correct.

## Customisation rules

- Keep the five root groups and their account types intact.
- Add personal accounts as child ledgers under the appropriate group.
- Never post directly to a group ledger.
- Do not delete a ledger with history; archive/deactivate it instead.
- Changing a ledger's account type is blocked when it has journal history or child ledgers.
- The seeder only upgrades the old app-created direct-child hierarchy. It does not rename or re-parent user-created ledgers.


## Opening balances and reporting

Enter opening balances as at the actual effective date, not the date the user happens to enter them. The opening-balance voucher is included in Trial Balance and Balance Sheet cumulative balances on and after that date. It is excluded from Profit & Loss activity for later reporting periods. Ledger Statements apply the opening voucher in chronological order, so transactions before the opening date are not incorrectly offset by a later opening amount.

Example: PNB Savings has a debit opening balance of ₹100 as at 30-Nov-2026. A later ₹20 bank payment dated 03-Dec-2026 credits PNB. The closing PNB balance is ₹80 Dr. A credit opening balance is entered with the Cr side selected and follows the reverse sign convention.
