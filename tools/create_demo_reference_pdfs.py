"""Generate the two presentation reference PDFs from checked project facts and captures."""
from pathlib import Path
from xml.sax.saxutils import escape
import json, gzip
from reportlab.lib import colors
from reportlab.lib.pagesizes import A4
from reportlab.lib.styles import getSampleStyleSheet, ParagraphStyle
from reportlab.lib.units import mm
from reportlab.platypus import SimpleDocTemplate, Paragraph, Spacer, Table, TableStyle, PageBreak, Image, KeepTogether
from reportlab.pdfbase import pdfmetrics
from reportlab.pdfbase.ttfonts import TTFont
from PIL import Image as PILImage

ROOT=Path(__file__).resolve().parents[1]
OUT=ROOT/'output/pdf'; OUT.mkdir(parents=True,exist_ok=True)
TMP=ROOT/'tmp/pdfs'; TMP.mkdir(parents=True,exist_ok=True)
FONT=Path('/System/Library/Fonts/Supplemental')
pdfmetrics.registerFont(TTFont('AppArial',str(FONT/'Arial.ttf')))
pdfmetrics.registerFont(TTFont('AppArialBold',str(FONT/'Arial Bold.ttf')))
pdfmetrics.registerFontFamily('AppArial',normal='AppArial',bold='AppArialBold',italic='AppArial',boldItalic='AppArialBold')
W,H=A4; CW=W-36*mm
GREEN=colors.HexColor('#246c49'); INK=colors.HexColor('#20382d'); PALE=colors.HexColor('#edf4ee'); MUTED=colors.HexColor('#617168'); LINE=colors.HexColor('#d9e3dc')
s=getSampleStyleSheet()
for key in ['Normal','BodyText']:s[key].fontName='AppArial'
s.add(ParagraphStyle(name='Cover',fontName='AppArialBold',fontSize=32,leading=38,textColor=INK,spaceAfter=16))
s.add(ParagraphStyle(name='TitleX',fontName='AppArialBold',fontSize=21,leading=26,textColor=INK,spaceAfter=14))
s.add(ParagraphStyle(name='SubX',fontName='AppArialBold',fontSize=12,leading=16,textColor=GREEN,spaceBefore=10,spaceAfter=5))
s.add(ParagraphStyle(name='BodyX',fontName='AppArial',fontSize=10,leading=14.7,textColor=INK,spaceAfter=8))
s.add(ParagraphStyle(name='SmallX',fontName='AppArial',fontSize=8.4,leading=11.5,textColor=MUTED,spaceAfter=6))
s.add(ParagraphStyle(name='CellX',fontName='AppArial',fontSize=8.7,leading=12,textColor=INK))
s.add(ParagraphStyle(name='HeadX',fontName='AppArialBold',fontSize=9,leading=12,textColor=colors.white))
def p(t,style='BodyX'):return Paragraph(t,s[style])
def body(t):return p(t)
def sub(t):return p(t,'SubX')
def bullet(t):return p('• '+t)
def callout(t):
 t=Table([[p(t)]],colWidths=[CW]);t.setStyle(TableStyle([('BACKGROUND',(0,0),(-1,-1),PALE),('BOX',(0,0),(-1,-1),.5,LINE),('LEFTPADDING',(0,0),(-1,-1),12),('RIGHTPADDING',(0,0),(-1,-1),12),('TOPPADDING',(0,0),(-1,-1),10),('BOTTOMPADDING',(0,0),(-1,-1),4)]));return t

def table(head,rows,widths=None):
 data=[[p(escape(x),'HeadX') for x in head]]+[[p(escape(str(x)),'CellX') for x in row] for row in rows]
 t=Table(data,colWidths=widths or [CW/len(head)]*len(head),repeatRows=1,hAlign='LEFT')
 t.setStyle(TableStyle([('BACKGROUND',(0,0),(-1,0),GREEN),('ROWBACKGROUNDS',(0,1),(-1,-1),[colors.white,PALE]),('VALIGN',(0,0),(-1,-1),'TOP'),('LEFTPADDING',(0,0),(-1,-1),8),('RIGHTPADDING',(0,0),(-1,-1),8),('TOPPADDING',(0,0),(-1,-1),8),('BOTTOMPADDING',(0,0),(-1,-1),8),('LINEBELOW',(0,0),(-1,0),.5,GREEN)]));return t

def footer(c,d):
 c.setStrokeColor(LINE);c.line(18*mm,16*mm,W-18*mm,16*mm)
 c.setFont('AppArial',8);c.setFillColor(MUTED)
 c.drawString(18*mm,11*mm,'CROP COMPASS  |  Demo reference  |  17 December 2026')
 c.drawRightString(W-18*mm,11*mm,str(d.page))

def build(name,pages):
 story=[]
 for i,(title,items) in enumerate(pages):
  if i:story.append(PageBreak())
  story.append(p(title,'TitleX'))
  story.extend(items)
 SimpleDocTemplate(str(OUT/name),pagesize=A4,rightMargin=18*mm,leftMargin=18*mm,topMargin=20*mm,bottomMargin=23*mm,title=name.replace('_',' ').replace('.pdf',''),author='Crop Compass project team').build(story,onFirstPage=footer,onLaterPages=footer)

pages=[]
def page(title,*items):pages.append((title,list(items)))
page('Crop Compass<br/>The complete project journey',
 Spacer(1,12*mm),p('Technology, implementation and viva handbook','Cover'),
 body('A practical reference for explaining what was built, why each technology was used, how the data moves, and what can honestly be demonstrated.'),
 callout('<b>The one-sentence idea</b><br/>Crop Compass helps a Karnataka farmer compare reported mandi prices, estimate where transport-adjusted proceeds are highest, and interpret the latest price against matching historical reports.'),
 sub('How to read this handbook'),
 body('Read pages 2-5 to recover the overall story. Pages 6-14 explain the implementation. Pages 15-18 cover verification, the presentation, viva questions and limitations.'),
 sub('What is actually delivered'),
 bullet('An Android app using Kotlin, XML resources and ViewBinding, with four fixed navigation tabs.'),
 bullet('Offline price history, online refresh, personalised mandi views, grade-aware comparisons, transport estimates and cautious sell/hold signals.'),
 bullet('A Node.js account backend with SQLite, bcrypt password hashes and JWT sessions.'),
 body('<b>Project:</b> github.com/pradhyumnaka-118/CropCompass_MobileApp<br/><b>Baseline source commit:</b> 9dae81b<br/><b>Prepared:</b> 17 December 2026'),
 p('This handbook reflects the checked source, bundled data, existing test results and captured UI. It is not a claim that every real-device or production scenario has been tested.','SmallX'))
page('01 / The journey from viewer to decision tool',
 body('The app evolved by adding one useful decision at a time while retaining the existing Android design and four-tab navigation.'),
 table(['Step','What changed','Why it mattered'],[
 ('Foundation','Welcome, Today, crop search, comparison and a local snapshot.','A farmer could inspect reported prices without a continuous network connection.'),
 ('Stage 0','Match mandi, commodity and variety; later preserve grade and units too.','Stop comparing unlike agricultural products as though they were the same.'),
 ('Stage 1','Audit and retain genuine historical source reports in a compact offline bundle.','Enable meaningful 7-day, 30-day, 6-month and 1-year comparisons where reports exist.'),
 ('Stage 2','Room-backed district, dependent mandi and crop preferences; account sync.','Make the app open on the farmer’s own mandi and crop.'),
 ('Stage 3','Exact variety/grade ranking after estimated transport; sensitivity and chart.','The highest quoted price does not necessarily give the highest proceeds.'),
 ('Stage 4','Same-key 30-day signal and a gated moving-average estimate.','Explain the current price relative to its own history without pretending certainty.'),
 ('Presentation fixes','Visible loading/retry, stale labels, grouped queries, paged cards, cleaner account forms.','Avoid misleading recency and reduce empty-screen and navigation problems.')],[42*mm,68*mm,CW-110*mm]),
 sub('A useful way to tell the story'),
 body('“We began with access to prices. We then fixed comparability, added real history and personalisation, and finally used that history to support where-and-when selling decisions.”'),
 p('The repository does not define a separate numbered Stage 5 feature specification. Do not invent one in the presentation.','SmallX'))
page('02 / Android technologies and their jobs',
 table(['Technology','Where and why it is used'],[
 ('Kotlin 2.0.21','App logic, typed data models, coroutine-based tasks and pure comparison/decision functions.'),
 ('Android XML + ViewBinding','Welcome/main-shell layout resources, theme, menu and safe bindings. Screen bodies also use programmatically created Android Views; this is not a Compose app.'),
 ('Activities + Fragments','OnboardingActivity starts MainActivity through an explicit Intent. MainActivity hosts MainTabFragment views for the tabs.'),
 ('Material Components 1.12.0','Existing themed buttons, input boxes, cards, bottom navigation and Material authentication dialogs.'),
 ('Room 2.6.1 + SQLite','Persistent on-device mandi and price history; SQL queries, entities, indices and versioned migrations.'),
 ('KSP 2.0.21-1.0.28','Compile-time symbol processing for Room-generated database code.'),
 ('Kotlin coroutines + AndroidX lifecycle','Work away from the main thread, cancellation when a fragment view closes, safe asynchronous UI updates.'),
 ('Retrofit 2.11.0 + Gson','Typed HTTP services and JSON conversion for market refresh and account requests.'),
 ('OkHttp','HTTP transport, request headers and price-refresh timeouts underneath Retrofit.'),
 ('WorkManager 2.10.0','A unique daily refresh job constrained to connected networks, with retry after failure.'),
 ('MPAndroidChart v3.1.0','Comparison charts and a top-five net-income bar chart. Charts are present in the current app.'),
 ('SharedPreferences + encrypted preferences','Local farming selections and separate encrypted session-token persistence.')],[54*mm,CW-54*mm]),
 p('Build configuration: Android Gradle Plugin 8.7.3, compile/target SDK 35, minimum API 24 (Android 7.0). The project was built using JDK 21; Java/Kotlin bytecode targets are 17.','SmallX'))
page('03 / Backend, data and development tools',
 table(['Technology','Actual role'],[
 ('Node.js 20+ + Express 4','Account HTTP server; request parsing, route handlers and authentication middleware.'),
 ('better-sqlite3 11','Backend users database, separate from the Android Room database. WAL journaling is enabled.'),
 ('bcryptjs 2','Salted password hashing at cost factor 12, and password verification at login.'),
 ('jsonwebtoken 9','Signs and verifies JWT bearer tokens; existing token lifetime is seven days.'),
 ('dotenv 16','Loads backend environment configuration such as port, signing secret and database path.'),
 ('Python data scripts','Fetch and paginate source reports, normalise fields, filter Karnataka, deduplicate and build compressed JSONL.'),
 ('JSON / JSONL / gzip','JSON APIs and coordinates; line-oriented historical records; a gzip-compressed asset keeps the APK compact.'),
 ('OpenStreetMap Nominatim','Previously generated coordinates, cached results and district fallback metadata. No extra geocoding was done for this handbook.'),
 ('Android Studio, Gradle wrapper, Android SDK','Edit/build/run workflow. A debug APK was built and installed on a Nothing Phone (2a).'),
 ('ADB + emulator','APK installation, app launch, instrumentation execution and UI screenshot capture.'),
 ('JUnit 4 + AndroidX Test + Espresso','Pure logic tests and emulator interaction/regression checks.'),
 ('Git + GitHub','Version history, checkpoint commits and the uploaded project structure including the APK.'),
 ('ReportLab + Pillow + MuPDF/pypdf','Generate, inspect and validate these two PDF deliverables; these are documentation tools, not Android runtime dependencies.')],[56*mm,CW-56*mm]),
 callout('<b>Not used in this implementation:</b> Jetpack Compose, Firebase authentication, a hosted ML prediction service, a live road-routing API or a guaranteed market-price feed.'))
page('04 / How the whole system fits together',
 body('There are two independent network paths: public market-price ingestion and private account/profile synchronisation. Neither replaces the local Room cache.'),
 table(['Layer','Responsibility and flow'],[
 ('1. Farmer interface','Welcome → explicit Intent → MainActivity → Today / Find mandi / Compare / Profile.'),
 ('2. Screen coordination','MainActivity and CompareDatesScreen read filters, launch coroutine work and render Android Views.'),
 ('3. Local price store','CropDao SQL reads Room. Bundled asset seeding and online refresh write dated PriceRecord rows.'),
 ('4. Decision functions','PriceComparisonLogic, BestMandiLogic and SellSignalLogic transform matching reports into comparisons and estimates.'),
 ('5. Preference store','SharedPreferences keeps district, mandi, crop and assumptions. Compare filters use a separate key from the profile mandi.'),
 ('6. Price network path','data.gov.in → Retrofit/OkHttp → JSON parsing → Room upsert → refreshed screens when requested.'),
 ('7. Account network path','Profile → AccountApi → Express → SQLite users. JWT returns to encrypted Android preferences.')],[47*mm,CW-47*mm]),
 sub('Explain the architecture accurately'),
 body('It is a small layered Android application, with screen coordination concentrated in MainActivity and extracted pure decision functions. It is not presented as a fully separated MVVM/Clean Architecture implementation.'),
 sub('Offline behaviour'),
 bullet('First launch seeds the actual bundled price reports into Room. Later launches read that persisted database.'),
 bullet('Price browsing and guest preferences do not require the account server. Previously downloaded reports remain available without internet.'),
 bullet('Account login/signup and fresh network reports need their respective services. Offline access does not mean prices are current.'))
page('05 / Real data: sources, coverage and pipeline',
 callout('<b>Verified directly from the bundled asset:</b> 289,730 price rows; 154 raw commodity names; 282 market/district labels; Karnataka only; 27 October 2025 to 14 December 2026. One additional JSONL line is metadata, not a price row.'),
 body('The sources are AGMARKNET / Ministry of Agriculture and Farmers Welfare reports exposed through the India Data Portal current APMC extract and the official data.gov.in variety-wise historical resource.'),
 table(['Pipeline step','What the project does'],[
 ('Extract','tools/build_state_dataset.py paginates current and historical source resources. The recorded history build requested a 400-day window.'),
 ('Select','data/state_config.json selects Karnataka. Rows outside the selected state are excluded.'),
 ('Clean','Trim labels; parse historical dates into ISO dates; align clear market-name variants; require identifiers and a positive valid modal price.'),
 ('Retain meaning','Keep source variety, grade and price unit. Historical arrival quantity is unavailable and stored as zero, not treated as measured arrivals.'),
 ('Deduplicate','Build-time key includes market, commodity, variety, grade and date. Source row IDs are retained when available.'),
 ('Package','Write gzip-compressed JSONL to app/src/main/assets/data/market_snapshot.bin. It streams into Room in batches, rather than loading a large JSON array.'),
 ('Update','Versioned seed/upsert adds bundled reports without clearing the farmer’s local preferences or downloaded history.')],[38*mm,CW-38*mm]),
 sub('Do not confuse the seed with the current device database'),
 body('The fresh Settings capture on the emulator shows <b>290,280 stored reports, 27 Oct 2025 to 17 Dec 2026</b>, after live refresh. That is an observed emulator state, not a universal count for every installation.'),
 p('The 154 names include non-crop source commodities. UI crop lists exclude the central livestock/non-crop set, so their visible count can be lower. All dates and prices are source observations, not invented history.','SmallX'))
page('06 / Storage model and online refresh',
 table(['Store / model','Fields and purpose'],[
 ('Room Mandi','id, name, district, state, latitude, longitude and geoConfidence. Unique mandi identity is name + district + state.'),
 ('Room PriceRecord','id, mandiId, market, commodity, variety, grade, ISO report date, minimum/modal/maximum, arrivals, optional sourceRecordId and priceUnit.'),
 ('Price identity / indices','Unique market + commodity + variety + grade + date; unique source ID when supplied; composite query indices for market/crop/grade/date searches.'),
 ('Room schema version 10','Migration history preserves the existing price store as fields and indices evolve. Source-less old grade values remain blank, not guessed.'),
 ('Local preferences','Farmer selections, dataset version, transport assumption, comparison selections and refresh metadata.'),
 ('Backend SQLite users','ID, email, bcrypt password_hash, name, district, mandi, preferred crop and timestamps. It does not hold the Android price history.')],[45*mm,CW-45*mm]),
 sub('Live refresh sequence'),
 body('Retrofit requests Karnataka records from api.data.gov.in in pages of 500, with a 40-page safety limit. It checks returned state, parses dd/MM/yyyy report dates, retains grade, writes market rows and price rows transactionally, and records the refresh time after success.'),
 bullet('The current API is not a complete historical backfill service; the separate offline build supplies the long history.'),
 bullet('Daily WorkManager refresh needs a network connection. App-open refresh checks a roughly 12-hour interval; manual refresh is also available.'),
 bullet('Network or parsing failures do not justify replacing cached prices with invented data. Refresh errors are recorded and retry is supported.'),
 sub('Known documentation/cleaning debt'),
 body('column_mapping.json is an older descriptive mapping and still says grade has no Room column. The current Kotlin model does store grade. It is not a general column-alias importer in the runtime. Also, the live parser defaults absent numeric values to zero rather than enforcing the same positive-modal cleaning as the bundle builder; avoid claiming all ingest paths have identical validation.'))
page('07 / Personalisation and the everyday screens',
 sub('Profile is the farmer’s starting point'),
 body('District options come from actual Room price coverage. The Mandi dropdown depends on the district and shows only reporting mandis, with their own latest report dates. Preferred crop also comes from Room, filtered by the editable central non-crop exclusion set.'),
 bullet('Save preferences works without an account. Signed-in saving also calls the backend and keeps a local copy.'),
 bullet('Find mandi starts with the preferred crop and identifies the saved mandi when matching reports exist. Compare also uses the saved defaults.'),
 sub('Today is “latest reported”, not necessarily today'),
 body('For a saved mandi, the banner shows that mandi’s own latest date. Cards are ordered by report recency, with the preferred crop given priority when it has a report. Reports over seven days old display stale/age text; reports over 30 days old belong in Older reports.'),
 body('With no valid saved mandi, the overview offers Choose your mandi and uses recent reporting mandis across districts. The app does not silently claim statewide dates are the selected mandi’s dates.'),
 sub('Search and detail'),
 body('Find mandi uses AutoCompleteTextView suggestions from actual commodities. Commodity detail shows the latest selected report, the same-key signal and comparison entry point. Long market lists reveal further cards through Show more.'),
 callout('<b>Words worth explaining:</b> Commodity = crop/product category. Variety = a specific type. Grade = source-reported quality class. Modal price = the source’s reported modal quotation, not an average we invented and not a guaranteed offer.'))
page('08 / Comparing dates without mixing products',
 body('A valid comparison must identify the same mandi, commodity, variety, grade and price unit on both dates. Mixing these can create a convincing but false “price movement”.'),
 table(['Case','Implemented behaviour'],[
 ('One mandi','Choose report dates and a variety/grade selection. Match the exact product identity across the dates.'),
 ('All Karnataka mandis','Filter one variety/grade, aggregate duplicate matching rows within each mandi, and compare matched mandi results. Do not treat all varieties as a single crop price.'),
 ('Quick comparison chips','7 days, 30 days, 6 months and 1 year look for actual stored reports. When an exact target is absent, use an earlier available report and show the selected dates.'),
 ('Result cards','Modal price is the headline. Mandi, variety/grade and secondary min/max values explain what the number represents.'),
 ('Unusual range','Flag min < 0.5 × modal or max > 1.5 × modal with “unusual min/max reported”. A flag is not proof of an error and does not alter the raw source value.'),
 ('Charts / market moves','Reported modal history and comparison charts do not fill missing dates. Statewide gainers/losers require matched available observations.')],[43*mm,CW-43*mm]),
 sub('The specific issue that motivated the fix'),
 body('Laxmeshwar APMC / Alasande Gram showed a large minimum-price fall while modal stayed close. Grade preservation and exact matching were added, followed by modal-first cards and unusual-range warnings. Same-grade source ranges can still be unusual; the app flags them instead of turning the minimum alone into selling advice.'),
 callout('<b>Demo explanation:</b> “We compare like with like. The modal value is the main comparison, and suspicious min/max reports remain visible with a caution.”'))
page('09 / Best mandi: the complete net-income calculation',
 body('The farmer selects a commodity, exact variety/grade, quantity, origin, radius and transport rate. The default quantity is 10 quintals. The default transport rate is <b>Rs 0.25 per quintal per km</b>, explicitly labelled an assumption.'),
 callout('<b>For each eligible mandi</b><br/>estimated road distance = Haversine(origin, mandi) × 1.3<br/>gross = reported modal price × quantity<br/>transport = estimated road distance × rate × quantity<br/><b>net = gross - transport</b>'),
 sub('Eligibility before ranking'),
 bullet('Use only Rs./Quintal reports for a quantity entered in quintals.'),
 bullet('Select the variety/grade pair reported by the most distinct mandis by default. Rank only the selected exact pair, taking each mandi’s latest matching row.'),
 bullet('Reports at most seven days old are eligible. Reports aged 8-30 days are visible as stale but unranked. Older reports are excluded.'),
 bullet('Require usable origin and destination coordinates. Apply the chosen estimated-road-distance radius: 50, 100, 150, 200 km or All Karnataka.'),
 sub('Outputs'),
 body('Rank by descending net income; tie-break by modal price, distance and mandi name. Cards show net for the selected quantity, modal quotation, transport cost, distance and date. Badges identify Best net income and Highest price. A top-five bar chart visualises the difference.'),
 sub('Why quantity matters - and when it does not'),
 body('With this linear cost assumption, changing quantity scales gross, transport and net equally. It does not change the ranking if every mandi uses the same quantity and rate. Fixed truck charges, storage, loading, fees and cultivation costs are outside this model.'),
 p('Net here means sale proceeds after assumed transport only. It is not farming profit and it is not a guaranteed amount a buyer will pay.','SmallX'))
page('10 / Coordinates, stale data and rate sensitivity',
 sub('Where the coordinates actually came from'),
 body('The market-price API does not supply latitude and longitude. tools/geocode_mandis.py used Nominatim queries based on market + district + Karnataka + India, a proper User-Agent, one request per second, caching and manual overrides. Results outside the configured Karnataka box were rejected.'),
 table(['Coverage','What it means'],[
 ('9 EXACT','The geocoder returned market-level coordinates. These remain provider results, not independently surveyed locations.'),
 ('265 DISTRICT','District-centre fallback coordinates. Their distances are labelled approximate; multiple mandis can share a centre.'),
 ('8 missing','No usable coordinates. They are omitted from distance ranking rather than assigned invented positions.')],[43*mm,CW-43*mm]),
 body('Haversine gives straight-line distance on a sphere. Multiplying by 1.3 estimates road travel; it is not a measured route, road-network calculation or navigation service. District fallback is a major accuracy limitation.'),
 sub('Current location safeguards'),
 body('Location requires permission, has a 20-second lookup timeout and is checked against latitude 11.5-18.5 / longitude 74.0-78.6. An invalid emulator fix outside Karnataka is rejected. The saved mandi can remain the origin.'),
 sub('The sensitivity line'),
 callout('For two offers, set their net proceeds equal:<br/><b>crossover rate = (modal1 - modal2) / (distance1 - distance2)</b><br/>The app labels whether their order swaps above or below that nonnegative rate. Quantity cancels because the cost model is linear.'),
 body('When distances are effectively equal, or there is no finite nonnegative crossover, a meaningful threshold cannot be shown. This note compares the current top two offers; a third mandi may become best at a different rate.'))
page('11 / Sell/hold signal and the simple estimate',
 body('The signal uses only the same mandi, commodity, variety, grade and unit as the current selected report. “Current” is the latest report being analysed, not a fabricated observation for the device’s calendar date.'),
 sub('History gates come before advice'),
 bullet('Exclude future rows relative to the selected report, nonpositive/nonfinite modal prices and mismatched identities.'),
 bullet('Group matching rows by report date and average within the date. Require at least 14 distinct report dates overall.'),
 bullet('Within the trailing 30 calendar days ending on the current report date, require at least 5 daily observations. Otherwise show Not enough history yet.'),
 callout('average30 = mean of eligible daily modal observations in that window<br/>deviation % = (current modal - average30) / average30 × 100'),
 table(['Condition','Displayed interpretation'],[
 ('Absolute deviation > 25%','Unusual move, check grade or source. This takes priority over sell/hold advice.'),
 ('More than +5%','Price above its 30-day average. Good time to sell.'),
 ('From -5% through +5%','Price is near its 30-day average.'),
 ('Less than -5%','Price below its 30-day average. Consider waiting if storage is possible.')],[53*mm,CW-53*mm]),
 sub('Estimate and error - no advanced ML claim'),
 body('The next-seven-day estimate is a single baseline: the mean of the last 14 matching report-date observations. It is not seven independently predicted daily prices. For each eligible target in the last 7 calendar days, the backtest predicts from the 14 prior observations only, so future data is not leaked.'),
 body('<b>MAE</b> is the mean absolute difference between each backtest prediction and its actual modal price, in the same price unit. Both estimate and MAE are hidden unless at least 5 eligible backtest points exist. Today shows only a short phrase; detail provides the full card. Thresholds are central constants in SellSignalLogic.kt.'),
 p('“Estimate, not advice.” The backtest checks a one-step rolling baseline; it does not validate accuracy seven days into the future. Irregular reporting, quality differences and market shocks remain limitations.','SmallX'))
page('12 / Accounts, login and synchronisation',
 table(['Endpoint','Responsibility'],[
 ('GET /health','Reports whether the local account service is running.'),
 ('POST /v1/auth/signup','Validate email/password and profile selections; create a unique user and salted password hash; return user and JWT.'),
 ('POST /v1/auth/login','Look up the account; compare bcrypt hash; return user and JWT only for valid credentials.'),
 ('GET /v1/me','Verify the bearer JWT and return the authenticated user’s saved profile.'),
 ('PATCH /v1/me','Verify the token and save the authenticated user’s profile fields.')],[55*mm,CW-55*mm]),
 sub('What happens when a farmer signs in'),
 body('AccountApi sends the form to the existing backend. The returned token is stored using Android encrypted preferences backed by a MasterKey. The user’s name, email and preferences are cached locally. Signed-in Profile replaces Your profile with the name and shows Log out at the top right.'),
 bullet('Login/signup controls are hidden while signed in. API entry points also reject account replacement until logout.'),
 bullet('Logout clears the local token; another account can then be used. Existing server JWT expiry is seven days.'),
 bullet('Signup requires an 8-128-character password on the server. The client applies its existing minimum-eight validation. Name remains optional.'),
 sub('Privacy and deployment boundary'),
 body('Backend SQLite stores hashes, never plaintext passwords. The current app uses an emulator-specific development URL, http://10.0.2.2:8000/. The APK is installed on the physical phone, but its phone login connection has not been configured. Offline price browsing still works.'),
 callout('<b>For the professor:</b> Demonstrate real authentication on the configured emulator/local server. Do not claim the phone’s login is ready or the backend is already hosted. Production would require HTTPS hosting, persistent storage, a stable signing secret, rate limits and backups.'))
page('13 / Reliability and UI smoothness work',
 body('Several fixes were about correctness and lifecycle, not visual redesign. The existing theme, fonts, cards, XML/Kotlin architecture and four navigation destinations were retained.'),
 table(['Problem found','Implementation response'],[
 ('Blank initial page while history seeds','Attach visible loading content immediately; show preparation progress and retry after failure.'),
 ('Slow large history import','Stream compressed records and write price batches inside a Room transaction; set seed-version metadata after completion.'),
 ('Old screen work updating after navigation','Launch screen work in fragment-view lifecycle coroutine scopes and cancel superseded Compare loads.'),
 ('Repeated expensive latest-history queries','Group latest report dates once and join to rows, avoiding a correlated history scan for each displayed row.'),
 ('Too many cards or searches at once','Debounce crop text changes by 250 ms and render long lists in groups of 20 with Show more.'),
 ('Refresh replacing a page during reading','Retain the current visible screen and scroll state while background data refreshes.'),
 ('Today empty after using statewide Compare','Separate the Compare mandi filter from the saved profile mandi key; repair invalid old saved selections.'),
 ('Crowded Profile form','Keep only farming selections in the guest page; show account fields in Material dialogs; signed-in name/header/logout is separate.'),
 ('Stale prices appearing current','Use mandi-specific report dates, explicit age labels and Older reports; exclude stale rows from fresh net-income ranking.')],[56*mm,CW-56*mm]),
 body('These changes reduce known sources of UI churn. They are not evidence of a measured frame-rate guarantee on every Android phone. Low storage, every possible network failure and real-device GPS accuracy were not exhaustively simulated.'))
page('14 / Verification, builds and the delivered phone app',
 sub('What was actually checked'),
 table(['Evidence','Coverage / limits'],[
 ('28 JVM unit tests passed','9 BestMandiLogic, 10 PriceComparisonLogic, 7 SellSignalLogic and 2 TodayPresentation tests in the latest recorded build.'),
 ('10-test full emulator regression pass','Earlier startup/navigation pass: history comparisons, profile defaults, stale handling, transport results, long lists and screen recreation.'),
 ('2 latest focused emulator tests passed','Guest/auth dialog visibility; real signup/login/logout; encrypted token retained across activity recreation; switching blocked until logout, then second account allowed.'),
 ('Isolated authentication test server','Disposable example.test accounts used a separate temporary SQLite database, preserving real account data.'),
 ('Physical-phone delivery','ADB installation reported Success on the Nothing Phone (2a) and launched the welcome activity. Full phone feature/auth regression was not run.'),
 ('Fresh Settings evidence','Emulator UI shows 290,280 reports through 17 December 2026 after refresh; seed statistics were separately checked directly from the asset.')],[55*mm,CW-55*mm]),
 sub('Commands and environment'),
 body('<b>Build:</b> ./gradlew assembleDebug<br/><b>Unit tests:</b> ./gradlew testDebugUnitTest<br/><b>UI test APK:</b> ./gradlew assembleDebugAndroidTest<br/><b>Install:</b> adb -s &lt;device-serial&gt; install -r CropCompass-debug.apk<br/><b>Backend:</b> cd backend, npm install, npm start'),
 body('The project uses the Gradle wrapper, Android SDK and a configured JDK. Unit tests verify pure calculations; instrumentation checks real Android UI behaviour. In the final focused automation run, system animations were temporarily disabled and then restored.'),
 p('This handbook generation does not rerun the application’s tests. It reports the previously recorded passes and separately checks the documentation facts and PDF output.','SmallX'))
page('15 / A clear five-minute professor demo',
 table(['Time','Action and what to say'],[
 ('0:00-0:30','Welcome: “This is a decision-support app for Karnataka farmers: where and when might selling make sense?”'),
 ('0:30-1:10','Profile: choose actual district → mandi → preferred crop. Explain local guest saving and optional backend sync. Avoid changing a real account’s credentials for the demo.'),
 ('1:10-1:50','Today: identify the mandi’s own latest report date, preferred crop and stale ages. “Latest report does not mean a fresh quote today.”'),
 ('1:50-2:40','Find mandi → Best mandi for me: use an actually recent crop and saved mandi. Show exact variety/grade, quantity, rate assumption, net cards and chart if available. Explain transport can change the best market.'),
 ('2:40-3:30','Compare dates: choose stored dates for a matching product. Show modal-first cards, report-date labels and unusual min/max caution. Use real available pairs, not arbitrary calendar dates.'),
 ('3:30-4:10','Commodity detail: show a same-grade signal. If sparse, explain Not enough history yet. If unusual, explain the source/grade warning. Do not force an estimate to appear.'),
 ('4:10-4:40','Settings: show the actual stored count/date range and last-refresh time. Explain the offline bundle plus live refresh path.'),
 ('4:40-5:00','Close: separate observations from assumptions. “Prices are reported; distance and transport are estimated; the signal is a transparent baseline, not advice.”')],[30*mm,CW-30*mm]),
 sub('Prepare tonight'),
 bullet('Open the installed app once and let seeding finish. Check the battery and selected mandi before the demo.'),
 bullet('Pick a commodity whose actual data supports the screen you want to demonstrate. Alasande Gram was used in earlier recent-report checks; recheck the date shown.'),
 bullet('Use guest mode for the phone’s offline demo. For authentication, keep the configured emulator and local Node server available.'),
 bullet('Keep the screenshot PDF open as a backup if a live service or reporting window is unavailable.'))
page('16 / Viva: answers worth remembering',
 sub('Why Room rather than only network requests?'),body('It preserves searchable history and works offline. Room adds typed entities, DAOs, migrations and query support over Android SQLite.'),
 sub('Why can’t the highest price simply be the best mandi?'),body('Transport varies with distance, quantity and rate. A further market can quote more per quintal but leave lower estimated net proceeds.'),
 sub('Is this machine learning?'),body('The deployed seven-day estimate is a simple moving-average baseline, not a trained ML service. The app explains its history gates and shows eligible backtest MAE.'),
 sub('What makes the comparison fair?'),body('Same mandi, crop, variety, grade and price unit. Statewide comparisons aggregate matching rows per mandi after applying the selected identity.'),
 sub('What is an assumption, and what is a measured observation?'),body('Report prices and dates come from sources. The transport rate and road multiplier are assumptions. Geocoded/district distances are approximations. Actual selling price still depends on quality and negotiation.'),
 sub('Why are some cards empty of advice?'),body('They deliberately refuse a signal without 14 matching report dates overall and 5 observations in the last 30 days. Estimate/MAE also need 5 backtest points.'),
 sub('What is MAE?'),body('Mean absolute error: average absolute prediction error in the price’s unit. It describes recent backtest performance, not a guarantee or probability interval.'),
 sub('How are passwords protected?'),body('The server stores salted bcrypt hashes and verifies them at login. The app stores a JWT session token in encrypted preferences, rather than storing the password.'),
 sub('Does the installed phone app need internet?'),body('The bundled and cached price views and guest selections work offline. New reports and backend authentication need connectivity, and the phone backend URL still needs configuration.'))
page('17 / File map, honest limits and next steps',
 table(['Location','Read this to explain'],[
 ('app/.../ui/MainActivity.kt','Screen coordination, Profile UI, seeding, preferences and chart integration.'),
 ('app/.../ui/CompareDatesScreen.kt','Date selection, variety/grade filtering, comparison results and charts.'),
 ('app/.../ui/*Logic.kt','Pure price-comparison, distance/net-income and sell-signal calculations.'),
 ('app/.../data/db/Entities.kt + CropDatabase.kt','Room data fields, schema migrations, indices and SQL queries.'),
 ('app/.../data/LivePriceRefresh.kt + AccountApi.kt','Public price refresh, scheduled worker, account HTTP calls and session persistence.'),
 ('backend/server.js + package.json','Express routes, password hashes, JWT middleware and server dependencies.'),
 ('tools/build_state_dataset.py + geocode_mandis.py','Historical bundle generation and prior geocoding workflow.'),
 ('docs/ + app/src/test + app/src/androidTest','Reports, implementation history, screenshots and regression evidence.')],[83*mm,CW-83*mm]),
 sub('Say these limitations openly'),
 bullet('Coverage is irregular. Market-name labels are not proof of distinct physical market sites. Prices are not guaranteed current offers.'),
 bullet('Most coordinates are district centres; no road-routing service is integrated. The net formula omits fees, fixed vehicle charges and cultivation/storage costs.'),
 bullet('The signal is descriptive and report-date anchored. A one-step rolling MAE is not a seven-day forecast accuracy certificate.'),
 bullet('The account server is a development service. HTTPS hosting and physical-phone authentication are future setup work.'),
 bullet('Some older repository documents are stale: the old concept list says charts were removed, and column_mapping.json predates grade storage. The checked current code and this handbook take precedence for this demo.'),
 p('<b>Evidence used:</b> README; IMPLEMENTATION_STATUS; PROJECT_REPORT; DATASETS; VIVA_QA; DEMO_SCRIPT; Gradle configuration; current Kotlin/SQL and Node source; compressed bundle statistics; geocode report; recorded test results and screenshots. No application feature was changed to generate these PDFs.','SmallX'))

build('Crop_Compass_Complete_Project_Journey.pdf',pages)

shots=[
 ('Welcome and entry point','welcome-report-current.png','The current welcome page introduces Crop Compass. Explore markets opens MainActivity through an explicit Android Intent.'),
 ('Today - latest statewide reports','today-startup-smoothness-fix.png','Latest reported prices from the cached dataset, with report dates and the Choose your mandi entry point. “Latest” does not guarantee a report today.'),
 ('Today - personalised mandi and signal','today-stage4-sell-signal.png','The saved mandi and preferred crop personalise the list. Each report remains dated, with a short same-history signal phrase where available.'),
 ('Find mandi - commodity search','find-rice-price-list-fixed.png','Autocomplete crop search displays actual reporting mandis and source varieties. This saved capture includes the Android keyboard during search.'),
 ('Best mandi - transport-adjusted ranking','best-mandi-net-income-fix.png','Exact variety/grade selection, quantity and an editable transport-rate assumption lead to ranked net proceeds. This saved calculation capture uses an entered test rate of Rs 1/quintal/km; the app default is Rs 0.25.'),
 ('Best mandi - origin safeguards','best-mandi-location-fix.png','The screen explains rejection of an out-of-Karnataka emulator location and retains the saved mandi origin. DISTRICT coordinate confidence means approximate distances.'),
 ('Best mandi - honest stale-data state','best-mandi-cashew-freshness-fix.png','Cashewnuts has no eligible current reports in this capture. The screen shows the actual latest report date and stale offers without ranking them as fresh.'),
 ('Compare dates - matched variety and grade','compare-grade-outlier-stage3.png','A single mandi and an exact product identity are compared across two real report dates. Modal price is the headline; min/max are secondary and unusual ranges are flagged.'),
 ('Commodity detail - unusual-move safeguard','sell-signal-stage4-fix.png','The latest report is evaluated against matching mandi, variety, grade and unit history. A large deviation triggers “Unusual move, check grade or source” rather than sell/hold advice.'),
 ('Profile - clean guest layout','profile-simplified-default.png','Guest Profile contains the real district, dependent mandi and preferred crop selectors, Save preferences, login/signup entry points and a smaller Settings link.'),
 ('Login dialog','profile-login-dialog.png','The themed Material dialog contains email, password, Log in and Cancel. No extra social authentication or unimplemented password-reset control is shown.'),
 ('Sign-up dialog','profile-signup-dialog.png','Name, email and password are separated from the default Profile page. The password minimum and salted-hash note explain the existing account workflow.'),
 ('Signed-in account and logout','profile-signed-in-account.png','A disposable test account demonstrates the name heading, visible account identity, Synced state and top-right Log out. Account switching is blocked until logout. The transient success toast is part of the capture.'),
 ('Settings - actual device coverage','settings-report-data-refresh.png','Fresh emulator capture: 290,280 cached reports, 27 October 2025 to 17 December 2026, after live refresh. This differs from the fixed bundle count because Room also retains fetched reports.'),
]
book=[]
book.append(('Crop Compass / Screenshot collection',[
 Spacer(1,6*mm),p('Important app screens<br/>for the project report','Cover'),
 body('Real emulator captures, arranged in product-flow order, with figure numbers and captions suitable for adapting into a report.'),
 callout('<b>Capture notes</b><br/>These are actual app screenshots, not mockups. Existing development captures are retained for features and states already demonstrated; current welcome, account and Settings captures are included. Different screenshots may show different saved selections and cached dates. No price is generated or altered for this document.'),
 sub('Figures and page guide'),
 *[p(f'{i:02d}. {escape(t)}  <font color="#617168">(page {i+1})</font>','SmallX') for i,(t,_,_) in enumerate(shots,1)],
 p('The screenshot booklet covers the important screens and error/stale states, not every dropdown choice or scroll position. Historical chart-only captures from earlier layouts were omitted to keep this collection focused on the current UI.','SmallX')]))
for n,(title,file,caption) in enumerate(shots,1):
 path=ROOT/'docs/screenshots'/file
 with PILImage.open(path) as im:iw,ih=im.size
 maxw=100*mm; maxh=207*mm
 scale=min(maxw/iw,maxh/ih)
 im=Image(str(path),width=iw*scale,height=ih*scale);im.hAlign='CENTER'
 book.append((f'Figure {n:02d} / {title}',[im,Spacer(1,5*mm),p('<b>Caption.</b> '+caption,'SmallX'),p('Source capture: docs/screenshots/'+file,'SmallX')]))
build('Crop_Compass_App_Screenshots.pdf',book)
print('Generated:',len(pages),'planned handbook pages and',len(book),'screenshot pages')
