from pathlib import Path
from reportlab.lib import colors
from reportlab.lib.enums import TA_CENTER, TA_LEFT
from reportlab.lib.pagesizes import A4
from reportlab.lib.styles import getSampleStyleSheet, ParagraphStyle
from reportlab.lib.units import mm
from reportlab.platypus import (SimpleDocTemplate, Paragraph, Spacer, Image, Table,
                                TableStyle, PageBreak, KeepTogether, HRFlowable)
from PIL import Image as PILImage

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / "output/pdf/Crop_Compass_Project_Overview.pdf"
OUT.parent.mkdir(parents=True, exist_ok=True)

INK = colors.HexColor("#17352B")
GREEN = colors.HexColor("#2D6A4F")
PALE = colors.HexColor("#EAF2EC")
MUTED = colors.HexColor("#5F7168")
LINE = colors.HexColor("#D8E2DB")
GOLD = colors.HexColor("#D4A84F")
W, H = A4

styles = getSampleStyleSheet()
styles.add(ParagraphStyle(name="CoverTitle", parent=styles["Title"], fontName="Helvetica-Bold", fontSize=31, leading=36, textColor=INK, alignment=TA_LEFT, spaceAfter=8))
styles.add(ParagraphStyle(name="CoverSub", parent=styles["Normal"], fontName="Helvetica", fontSize=13, leading=19, textColor=MUTED, spaceAfter=10))
styles.add(ParagraphStyle(name="Section", parent=styles["Heading1"], fontName="Helvetica-Bold", fontSize=20, leading=24, textColor=INK, spaceBefore=2, spaceAfter=10))
styles.add(ParagraphStyle(name="Sub", parent=styles["Heading2"], fontName="Helvetica-Bold", fontSize=12, leading=15, textColor=GREEN, spaceBefore=9, spaceAfter=4))
styles.add(ParagraphStyle(name="Body2", parent=styles["BodyText"], fontName="Helvetica", fontSize=9.2, leading=13.4, textColor=INK, spaceAfter=6))
styles.add(ParagraphStyle(name="Small", parent=styles["BodyText"], fontName="Helvetica", fontSize=7.5, leading=10, textColor=MUTED))
styles.add(ParagraphStyle(name="TableHead", parent=styles["BodyText"], fontName="Helvetica-Bold", fontSize=8.3, leading=10, textColor=colors.white))
styles.add(ParagraphStyle(name="TableCell", parent=styles["BodyText"], fontName="Helvetica", fontSize=8, leading=10.5, textColor=INK))
styles.add(ParagraphStyle(name="Callout", parent=styles["BodyText"], fontName="Helvetica-Bold", fontSize=9.2, leading=13, textColor=INK, leftIndent=7, rightIndent=7))

def P(txt, style="Body2"):
    return Paragraph(txt, styles[style])

def bullet(txt):
    return P("• " + txt)

def image(path, width=88*mm):
    source = ROOT / path
    prepared = ROOT / "tmp/pdfs" / (source.stem + "_rgb.jpg")
    prepared.parent.mkdir(parents=True, exist_ok=True)
    PILImage.open(source).convert("RGB").save(prepared, quality=92)
    im = Image(str(prepared))
    im.drawWidth = width
    im.drawHeight = width * im.imageHeight / im.imageWidth
    im.hAlign = "CENTER"
    return im

def callout(text, bg=PALE):
    t = Table([[P(text, "Callout")]], colWidths=[W-42*mm])
    t.setStyle(TableStyle([("BACKGROUND", (0,0),(-1,-1),bg), ("BOX",(0,0),(-1,-1),0.6,LINE),
                           ("LEFTPADDING",(0,0),(-1,-1),10), ("RIGHTPADDING",(0,0),(-1,-1),10),
                           ("TOPPADDING",(0,0),(-1,-1),8), ("BOTTOMPADDING",(0,0),(-1,-1),8)]))
    return t

def table(rows, widths):
    data=[]
    for ri,row in enumerate(rows):
        data.append([P(str(v), "TableHead" if ri==0 else "TableCell") for v in row])
    t=Table(data,colWidths=widths,repeatRows=1,hAlign="LEFT")
    t.setStyle(TableStyle([("BACKGROUND",(0,0),(-1,0),GREEN), ("GRID",(0,0),(-1,-1),0.4,LINE),
                           ("VALIGN",(0,0),(-1,-1),"TOP"), ("ROWBACKGROUNDS",(0,1),(-1,-1),[colors.white,colors.HexColor("#F6F9F6")]),
                           ("LEFTPADDING",(0,0),(-1,-1),6), ("RIGHTPADDING",(0,0),(-1,-1),6),
                           ("TOPPADDING",(0,0),(-1,-1),6), ("BOTTOMPADDING",(0,0),(-1,-1),6)]))
    return t

def footer(canvas, doc):
    canvas.saveState()
    canvas.setStrokeColor(LINE); canvas.setLineWidth(.6)
    canvas.line(21*mm, 15*mm, W-21*mm, 15*mm)
    canvas.setFont("Helvetica", 7.5); canvas.setFillColor(MUTED)
    canvas.drawString(21*mm, 10*mm, "CROP COMPASS  |  PROJECT OVERVIEW  |  SOURCE-BASED DESCRIPTION")
    canvas.drawRightString(W-21*mm,10*mm,f"{doc.page}")
    canvas.restoreState()

doc=SimpleDocTemplate(str(OUT),pagesize=A4,rightMargin=21*mm,leftMargin=21*mm,topMargin=18*mm,bottomMargin=22*mm,
                      title="Crop Compass - Project Overview",author="Crop Compass Project Team",subject="Client and AI handoff overview")
story=[]

# Cover
story += [Spacer(1,12*mm), P("CROP COMPASS", "CoverSub"), P("Project overview", "CoverTitle"),
          P("A concise, implementation-grounded guide to the Android app, its user journeys, data, and current boundaries.", "CoverSub"),
          HRFlowable(width="100%",thickness=2,color=GOLD,spaceBefore=5,spaceAfter=13),
          callout("CLIENT HANDOFF DOCUMENT  •  Prepared from the repository documentation, application source, bundled dataset notes, and included UI captures."),
          Spacer(1,9*mm),
          P("Product purpose", "Sub"),
          P("Crop Compass is an Android demonstration app for browsing a bundled historical snapshot of Indian wholesale market prices and arrivals. It helps a user inspect the latest available listed prices, compare listed mandis for a crop, review recorded arrivals, and save a small local profile.") ,
          Spacer(1,3*mm), P("Document status", "Sub"),
          P("Describes the implementation represented in this repository. Screen images are supplied project captures; data statements and technical descriptions are checked against the accompanying source and documentation. Prices shown in screen captures are illustrative historical records from the bundled snapshot, not current quotations.", "Body2"),
          PageBreak()]

# Summary and journeys
story += [P("01  |  Executive summary", "Section"),
          P("Crop Compass is a small, offline-first Android app prototype built around four market tasks. A welcome screen leads to the main app, where bottom navigation opens Today, Find mandi, Season, and Profile. The app seeds a compact market snapshot into a local Room database and reads that database for market views. Profile values are stored on the same device.")]
story.append(table([["At a glance","Implemented scope"],
                    ["Platform","Android application; Kotlin UI logic, XML layouts, ViewBinding"],
                    ["Navigation","Welcome activity to main activity; four bottom navigation tabs"],
                    ["Market data","157 selected crop labels; 622 bundled market price records"],
                    ["Storage","Room / SQLite for market records; SharedPreferences for profile"],
                    ["Connectivity","Bundled snapshot supports browsing without a live service"],
                    ["Build","Gradle Android project; application ID com.cropcompass.app; version 1.0"]], [37*mm, W-79*mm]))
story += [Spacer(1,5*mm),P("Primary user journey", "Sub"),
          P("1. Open the welcome screen.  2. Tap <b>Explore markets</b>.  3. Review the latest available crop prices or search a crop.  4. Compare listed mandi prices and dates.  5. Review the included arrivals summary.  6. Optionally save name, district, and a preferred crop in Profile."),
          callout("Data interpretation: the bundled snapshot is historical, with an overall source-extract end date of 31 May 2026. Dates vary by crop. The app does not fetch live market prices."),
          P("Intended value", "Sub"),
          P("The app puts a small set of market records into a simple mobile browsing flow. Its useful demo value is fast crop lookup, comparison across the listed mandis, and visibility of the reporting date alongside each price.") ,PageBreak()]

# Screens
story += [P("02  |  Screens and scenarios", "Section"),
          P("The following captures show the UI included with the project. Captions describe the behavior implemented in the source; they do not imply live services or market recommendations."),
          P("Welcome and entry", "Sub"),
          P("A single call to action opens the main market experience through an explicit Android Intent."),
          image("docs/screenshots/welcome.png",70*mm),PageBreak(),
          P("02  |  Screens and scenarios (continued)", "Section"),
          P("Today: latest prices", "Sub"),
          P("Displays a short featured list of latest available records, with price per quintal, mandi location, and record date. A snapshot badge identifies the data boundary."),
          image("docs/screenshots/today.png",70*mm),PageBreak(),
          P("02  |  Screens and scenarios (continued)", "Section"),
          P("Find mandi: crop price comparison", "Sub"),
          P("An autocomplete field searches bundled crop names. Results are ordered by modal price; the highest listed result is called out, followed by the other matching markets. Each result includes its location and record date."),
          image("docs/screenshots/find-mandi.png",70*mm),PageBreak(),
          P("02  |  Screens and scenarios (continued)", "Section"),
          P("Season: recorded arrivals", "Sub"),
          P("Shows a ranked summary of arrivals across the included market records. This is a bundled-record summary, not a forecast or a complete seasonal total."),
          image("docs/screenshots/season.png",70*mm),PageBreak(),
          P("02  |  Screens and scenarios (continued)", "Section"),
          P("Profile: on-device preferences", "Sub"),
          P("The profile form accepts a name and district, and lets the user select a preferred crop. Saving writes these values to Android SharedPreferences on the device and shows a confirmation message. No account or cloud sync is implemented."),
          image("docs/screenshots/profile.png",70*mm),Spacer(1,4*mm),
          callout("UI evidence note: screenshots are project-provided captures. Values and visible content can differ from a fresh installation or later dataset build.") ,PageBreak()]

# Features and behavior
story += [P("03  |  Feature behavior", "Section"),
          table([["Area","What the current implementation does","Important interpretation"],
                 ["Today","Selects the latest dated record per crop, prioritizes a short featured crop list, and shows up to eight cards.","A crop's latest record date can differ from another crop's date."],
                 ["Find mandi","Searches crop names, groups matching records by crop and mandi, selects the latest record per mandi, then sorts by modal price descending.","Search comparison is across listed records; it does not rank by distance or the user's district."],
                 ["Season","Sums recorded arrivals by crop across bundled rows and displays a ranked list with proportional bars.","The snapshot selection is limited; this is not a full seasonal analysis or forecast."],
                 ["Profile","Stores name, district, and preferred crop locally and restores saved values when reopened.","Profile data is local to this app installation and device."]], [28*mm, 84*mm, W-133*mm]),
          P("Terminology", "Sub"),
          bullet("<b>Modal price:</b> the modal market price field in the source record, shown in rupees per quintal."),
          bullet("<b>Arrivals:</b> recorded quantity in metric tonnes in the source data."),
          bullet("<b>Mandi:</b> wholesale agricultural market; the app's market card displays the source market, district, and state when available."),
          P("Error and empty states", "Sub"),
          P("The app includes user-facing empty states for unavailable price, search, or arrivals results. If initial bundled data loading fails, it shows a toast that the bundled market data could not be loaded.") ,PageBreak()]

# Data and architecture
story += [P("04  |  Data, provenance, and processing", "Section"),
          P("The project documentation identifies the source as the India Data Portal Agriculture Marketing collection, dataset “APMC Arrivals And Prices (New Source),” sourced from AGMARKNET and the Government of India Ministry of Agriculture and Farmers Welfare. The collection's stated license is Open Data Commons Attribution License. Source links: <link href='https://indiadataportal.com/p/agriculture-marketing' color='#2D6A4F'>India Data Portal Agriculture Marketing</link>; <link href='https://ckan.indiadataportal.com/dataset/agriculture-marketing/resource/13f9964a-9398-4d49-a7b8-2f57c2396c48' color='#2D6A4F'>dataset resource</link>; <link href='https://ceda.ashoka.edu.in/data-portal/?sf=829' color='#2D6A4F'>CEDA source and methodology notes</link>."),
          table([["Dataset detail","Repository-documented value"],
                 ["Full source extract","3,861,467 source rows and 388 commodity labels"],
                 ["Source date span","27 October 2025 through 31 May 2026"],
                 ["Bundled app subset","157 crop labels and 622 price rows"],
                 ["Bundled row date span","2 March 2026 through 31 May 2026"],
                 ["Price / arrivals units","Rupees per quintal / metric tonnes"],
                 ["Selection summary","For each selected crop, the latest available crop date; one highest-modal-price variety per mandi; up to five mandis with the highest modal prices across India"]], [42*mm, W-84*mm]),
          P("Local data path", "Sub"),
          P("The JSON asset is parsed on first launch when the Room price table is empty. Market rows are deduplicated by market name, district, and state; price records refer to a market ID. Subsequent screens query Room rather than importing data from a network endpoint."),
          P("Data cautions for client-facing use", "Sub"),
          bullet("These records are historical and not live. Always use the date printed with each result."),
          bullet("A crop's “latest” date may be earlier than the overall snapshot end date."),
          bullet("The highest listed price is not a nearest or most accessible market recommendation."),
          bullet("Confirm any quote with the market before making a selling decision."),
          PageBreak()]

story += [P("05  |  Technical design", "Section"),
          table([["Layer","Implementation in this project"],
                 ["UI","Kotlin activities/fragments; Android XML layouts; ViewBinding; Material components"],
                 ["Navigation","OnboardingActivity launches MainActivity; MainActivity replaces the tab fragment based on bottom navigation selection"],
                 ["Persistence","Room database with Mandi and PriceRecord entities; SharedPreferences for profile fields"],
                 ["Data loading","Bundled market_snapshot.json parsed on an IO dispatcher, then inserted into Room"],
                 ["Async work","Lifecycle coroutine scope; database read/write calls use suspend DAO methods"],
                 ["Testing assets","Unit and instrumentation test source and generated test reports are present in the repository"]], [33*mm, W-75*mm]),
          P("Core record model", "Sub"),
          P("<b>Mandi</b> stores a generated ID plus market name, district, and state, with a unique index across those location fields. <b>PriceRecord</b> stores the mandi ID, crop label, variety, date, min/modal/max prices, arrivals, and optional source record ID."),
          P("Build configuration", "Sub"),
          P("The Android module uses compile SDK 35, minimum SDK 24, target SDK 35, Kotlin JVM target 17, and application version 1.0 (version code 1). The project README states Android Studio with JDK 21 and Android SDK 35+ as the setup path; Gradle wrapper is included."),
          P("Selected project areas", "Sub"),
          table([["Area","Purpose"],["app/src/main/java/.../ui/","Activities and market tab rendering"],["app/src/main/java/.../data/db/","Room entities, DAO, database and migration"],["app/src/main/assets/data/","Bundled market data assets"],["app/src/main/res/","Android XML layouts, navigation, colors and themes"],["docs/","Dataset notes, project report, demo guide and supporting documentation"]], [66*mm, W-108*mm]),
          PageBreak()]

story += [P("06  |  Scope, boundaries, and handoff", "Section"),
          P("What is implemented", "Sub"),
          bullet("Welcome flow and four navigable market/profile tabs."),
          bullet("Offline browsing of the bundled market snapshot after local seeding."),
          bullet("Crop autocomplete and listed-price sorting for matching crop records."),
          bullet("Local profile persistence."),
          P("Not represented as current capabilities", "Sub"),
          bullet("No live price feed, server API, user account, or cloud synchronization."),
          bullet("No nearby-market distance ranking or district-based recommendation."),
          bullet("No forecast, notification/alert system, map workflow, camera reporting, or CSV import workflow in this simplified app."),
          P("Reproduction / build", "Sub"),
          P("Open the project in Android Studio, sync Gradle, then run the <b>app</b> configuration on an emulator or device. The README also documents <font name='Courier'>./gradlew assembleDebug</font>. A debug APK copy is present at the project root as <font name='Courier'>CropCompass-debug.apk</font>."),
          P("Source references for follow-up", "Sub"),
          P("For deeper technical review, consult the repository's README, DATASETS.md, DATABASE.md, PROJECT_REPORT.md, DEMO_SCRIPT.md, and the Kotlin source under the UI and database packages. The bundled snapshot and exact crop selection are also included in the repository."),
          Spacer(1,4*mm),callout("Client summary: Crop Compass is a focused Android prototype that makes a finite, dated AGMARKNET-derived dataset easy to browse. Its main strengths are offline availability and clear crop-to-market price comparison; its key boundary is that the snapshot is historical, limited, and not a source of live or personalized selling advice.")]

doc.build(story,onFirstPage=footer,onLaterPages=footer)
print(OUT)
