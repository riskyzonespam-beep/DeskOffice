package com.example.deskoffice.data.templates

import com.example.deskoffice.model.*

data class DocumentTemplateSpec(
    val id: String,
    val title: String,
    val category: String,
    val description: String,
    val accentColorHex: Long,
    val builder: () -> OfficeDocument
)

/**
 * Provides all 18 professional built-in document templates for academic, business,
 * publishing, and personal workflows (English & Bengali).
 */
object BuiltInTemplates {

    val all: List<DocumentTemplateSpec> = listOf(
        DocumentTemplateSpec(
            id = "tpl_application",
            title = "Official Application",
            category = "Applications",
            description = "Formal leave or administrative application letter",
            accentColorHex = 0xFF185ABD
        ) {
            OfficeDocument(
                title = "Leave Application",
                blocks = listOf(
                    p("Date: December 1, 2026", bold = true),
                    p("To\nThe Principal / Manager\nOrganization Name", spaceAfter = 12f),
                    p("Subject: Application for Leave of Absence", bold = true),
                    p("Dear Sir/Madam,"),
                    p("I respectfully request leave of absence for three days due to personal family matters. I will ensure all pending responsibilities are completed prior to my departure."),
                    p("Sincerely,\n[Your Name]\n[Designation / ID]", spaceBefore = 12f)
                )
            )
        },
        DocumentTemplateSpec(
            id = "tpl_official_letter",
            title = "Official Letter (বাংলা)",
            category = "Official Letters",
            description = "দাপ্তরিক পত্র ও সরকারি আবেদনপত্রের আদর্শ কাঠামো",
            accentColorHex = 0xFF0078D4
        ) {
            OfficeDocument(
                title = "দাপ্তরিক পত্র",
                languageCode = "bn-BD",
                blocks = listOf(
                    p("গণপ্রজাতন্ত্রী বাংলাদেশ সরকার / প্রতিষ্ঠান", style = "Heading 2", align = TextAlignMode.CENTER, font = "SolaimanLipi", bold = true),
                    p("স্মারক নং: ২০২৬/০১/৪৫                    তারিখ: ০১ ডিসেম্বর ২০২৬", font = "SolaimanLipi"),
                    p("বিষয়: বার্ষিক প্রতিবেদন প্রেরণ প্রসঙ্গে।", font = "SolaimanLipi", bold = true),
                    p("মহোদয়,\nউপর্যুক্ত বিষয়ের পরিপ্রেক্ষিতে জানানো যাচ্ছে যে, অত্র দপ্তরের ২০২৬ সালের বার্ষিক কার্যবিবরণী পরবর্তী প্রয়োজনীয় ব্যবস্থা গ্রহণের জন্য এতদসঙ্গে প্রেরণ করা হলো।", font = "SolaimanLipi"),
                    p("বিনীত,\nস্বাক্ষর ও পদবী", font = "SolaimanLipi", spaceBefore = 16f)
                )
            )
        },
        DocumentTemplateSpec(
            id = "tpl_business_letter",
            title = "Business Letter",
            category = "Business Letters",
            description = "Corporate letterhead proposal & correspondence",
            accentColorHex = 0xFF103F91
        ) {
            OfficeDocument(
                title = "Business Proposal Letter",
                sections = listOf(DocumentSection(headerText = "ACME ENTERPRISES • CORPORATE OFFICE", pageBorder = PageBorderConfig(true, 0xFF185ABD, 1f))),
                blocks = listOf(
                    p("ACME ENTERPRISES", style = "Title", font = "Cambria", bold = true, color = 0xFF185ABD),
                    p("Ref: BIZ/2026/109 | December 1, 2026", font = "Calibri", color = 0xFF605E5C),
                    p("Dear Client Partner,"),
                    p("Thank you for considering Acme Enterprises for your upcoming Q1 infrastructure expansion. Attached below is our executive milestone summary."),
                    TableBlock(rows = listOf(
                        TableRow(cells = listOf(TableCell(text = "Phase", bold = true, backgroundColorHex = 0xFFD9E1F2), TableCell(text = "Deliverable", bold = true, backgroundColorHex = 0xFFD9E1F2), TableCell(text = "Budget ($)", bold = true, backgroundColorHex = 0xFFD9E1F2))),
                        TableRow(cells = listOf(TableCell(text = "Phase 1"), TableCell(text = "Architecture & Setup"), TableCell(text = "4500"))),
                        TableRow(cells = listOf(TableCell(text = "Phase 2"), TableCell(text = "Deployment & Training"), TableCell(text = "3200"))),
                        TableRow(cells = listOf(TableCell(text = "Total"), TableCell(text = "Combined"), TableCell(text = "7700", formula = "=SUM(ABOVE)", bold = true)))
                    ))
                )
            )
        },
        DocumentTemplateSpec(
            id = "tpl_cv_resume",
            title = "Modern CV / Resume",
            category = "CV / Resume",
            description = "Clean executive resume with skills & experience",
            accentColorHex = 0xFF2B579A
        ) {
            OfficeDocument(
                title = "Curriculum Vitae",
                blocks = listOf(
                    p("RAHMAN KARIM", style = "Title", bold = true, color = 0xFF185ABD),
                    p("Senior Software Engineer • Dhaka • rahman@example.com", style = "Subtitle", color = 0xFF605E5C),
                    p("PROFESSIONAL SUMMARY", style = "Heading 1", bold = true, color = 0xFF185ABD),
                    p("8+ years designing scalable offline-first mobile and desktop systems in Kotlin, C++, and Jetpack Compose."),
                    p("EXPERIENCE", style = "Heading 1", bold = true, color = 0xFF185ABD),
                    p("Lead Mobile Architect — TechCorp (2022–Present)", bold = true),
                    p("Led cross-functional engineering team delivering high-performance document rendering engines.", listType = ListType.BULLET),
                    p("EDUCATION", style = "Heading 1", bold = true, color = 0xFF185ABD),
                    p("B.Sc. in Computer Science & Engineering", bold = true)
                )
            )
        },
        DocumentTemplateSpec(
            id = "tpl_academic_assignment",
            title = "Academic Assignment",
            category = "Academic Assignments",
            description = "University coursework cover & structured answers",
            accentColorHex = 0xFF0B6A0B
        ) {
            OfficeDocument(
                title = "Academic Assignment",
                sections = listOf(DocumentSection(pageBorder = PageBorderConfig(true, 0xFF107C10, 1.5f))),
                blocks = listOf(
                    p("UNIVERSITY ASSIGNMENT", style = "Title", align = TextAlignMode.CENTER, bold = true),
                    p("Course: CSE-401 Algorithms & Complexity", align = TextAlignMode.CENTER, style = "Subtitle"),
                    p("Submitted By: Student Name (ID: 20261042)", align = TextAlignMode.CENTER),
                    PageBreakBlock(),
                    p("1. Problem Statement", style = "Heading 1", bold = true),
                    p("Analyze the time complexity of the recurrence relation below:"),
                    EquationBlock(latex = "T(n) = 2T\\left(\\frac{n}{2}\\right) + O(n \\log n)", equationNumber = 1)
                )
            )
        },
        DocumentTemplateSpec(
            id = "tpl_research_paper",
            title = "IEEE Research Paper",
            category = "Research Papers",
            description = "Two-column academic journal paper with equations",
            accentColorHex = 0xFF5C2D91
        ) {
            OfficeDocument(
                title = "Research Paper",
                sections = listOf(DocumentSection(columns = 2, columnDivider = true, headerText = "Journal of Applied Computing — 2026")),
                blocks = listOf(
                    p("Complex Script Shaping in Offline Document Engines", style = "Heading 1", align = TextAlignMode.CENTER, bold = true),
                    p("Abstract—This paper investigates high-speed Bengali glyph shaping and mathematical typesetting on resource-constrained mobile hardware.", italic = true),
                    p("I. Introduction", style = "Heading 2", bold = true),
                    p("Modern mobile publishing requires deterministic pagination, OpenType ligature resolution, and vector equation rendering."),
                    EquationBlock(latex = "\\int_{0}^{\\infty} e^{-x^2} dx = \\frac{\\sqrt{\\pi}}{2}", equationNumber = 1)
                )
            )
        },
        DocumentTemplateSpec(
            id = "tpl_thesis",
            title = "Thesis / Dissertation",
            category = "Thesis Documents",
            description = "Multi-chapter academic thesis with Table of Contents",
            accentColorHex = 0xFF881798
        ) {
            OfficeDocument(
                title = "Master Thesis",
                blocks = listOf(
                    p("A STUDY ON BENGALI TYPOGRAPHY & OCR", style = "Title", align = TextAlignMode.CENTER, bold = true),
                    p("A Thesis Submitted in Partial Fulfillment of the Requirements for the Degree of M.Sc.", align = TextAlignMode.CENTER),
                    PageBreakBlock(),
                    TocBlock(title = "Table of Contents"),
                    p("Chapter 1: Introduction", style = "Heading 1", bold = true),
                    p("1.1 Background and Motivation", style = "Heading 2", bold = true),
                    p("Bengali script features complex conjunct ligatures (যুক্তাক্ষর) and matra connectivity.")
                )
            )
        },
        DocumentTemplateSpec(
            id = "tpl_report",
            title = "Annual Financial Report",
            category = "Reports",
            description = "Executive report with data chart and financial table",
            accentColorHex = 0xFF005A9E
        ) {
            OfficeDocument(
                title = "Annual Report 2026",
                blocks = listOf(
                    p("ANNUAL PERFORMANCE REPORT", style = "Title", bold = true, color = 0xFF185ABD),
                    p("Executive Summary", style = "Heading 1", bold = true),
                    p("Revenue grew 28% year-over-year across core enterprise divisions."),
                    ShapeBlock(shapeType = ShapeType.CHART_BAR, text = "Quarterly Revenue (\$K)", widthPt = 320f, heightPt = 140f)
                )
            )
        },
        DocumentTemplateSpec(
            id = "tpl_question_paper",
            title = "Exam Question Paper",
            category = "Question Papers",
            description = "Academic exam sheet with equations & marks distribution",
            accentColorHex = 0xFFD83B01
        ) {
            OfficeDocument(
                title = "Final Examination Paper",
                blocks = listOf(
                    p("DEPARTMENT OF MATHEMATICS — FINAL EXAM", style = "Heading 1", align = TextAlignMode.CENTER, bold = true),
                    p("Time: 3 Hours                    Full Marks: 100", align = TextAlignMode.CENTER, bold = true),
                    p("Q1. Solve the quadratic equation and evaluate the definite integral:", bold = true),
                    EquationBlock(latex = "x = \\frac{-b \\pm \\sqrt{b^2 - 4ac}}{2a}", equationNumber = 1),
                    p("Q2. Prove the matrix determinant identity for any 2x2 invertible matrix.", bold = true),
                    EquationBlock(latex = "\\begin{vmatrix} a & b \\\\ c & d \\end{vmatrix} = ad - bc", equationNumber = 2)
                )
            )
        },
        DocumentTemplateSpec(
            id = "tpl_answer_sheet",
            title = "Structured Answer Sheet",
            category = "Answer Sheets",
            description = "Numbered examination answer script",
            accentColorHex = 0xFF008272
        ) {
            OfficeDocument(
                title = "Answer Script",
                blocks = listOf(
                    p("CANDIDATE ANSWER SHEET", style = "Heading 1", align = TextAlignMode.CENTER, bold = true),
                    p("Roll No: ____________   Reg No: ____________   Subject: Physics", bold = true),
                    p("Answer to Question No. 1:", style = "Heading 2", bold = true),
                    p("Write your detailed derivation and explanation here...")
                )
            )
        },
        DocumentTemplateSpec(
            id = "tpl_marksheet",
            title = "Student Marksheet",
            category = "Marksheets",
            description = "Academic transcript with auto-calculated total & average",
            accentColorHex = 0xFF107C10
        ) {
            OfficeDocument(
                title = "Academic Marksheet",
                sections = listOf(DocumentSection(pageBorder = PageBorderConfig(true, 0xFF107C10, 2f))),
                blocks = listOf(
                    p("ACADEMIC TRANSCRIPT / MARKSHEET", style = "Title", align = TextAlignMode.CENTER, bold = true),
                    p("Student Name: Nadia Sultana  |  Class: XII  |  Year: 2026", align = TextAlignMode.CENTER),
                    TableBlock(rows = listOf(
                        TableRow(cells = listOf(TableCell(text = "Subject", bold = true, backgroundColorHex = 0xFFE2EFDA), TableCell(text = "Marks", bold = true, backgroundColorHex = 0xFFE2EFDA), TableCell(text = "Grade", bold = true, backgroundColorHex = 0xFFE2EFDA))),
                        TableRow(cells = listOf(TableCell(text = "Bangla (বাংলা)"), TableCell(text = "92"), TableCell(text = "A+"))),
                        TableRow(cells = listOf(TableCell(text = "English"), TableCell(text = "88"), TableCell(text = "A+"))),
                        TableRow(cells = listOf(TableCell(text = "Mathematics"), TableCell(text = "96"), TableCell(text = "A+"))),
                        TableRow(cells = listOf(TableCell(text = "Total Marks", bold = true), TableCell(text = "276", formula = "=SUM(ABOVE)", bold = true), TableCell(text = "GPA 5.00", bold = true)))
                    ))
                )
            )
        },
        DocumentTemplateSpec(
            id = "tpl_certificate",
            title = "Certificate of Achievement",
            category = "Certificates",
            description = "Landscape award certificate with signature line",
            accentColorHex = 0xFFC59B27
        ) {
            OfficeDocument(
                title = "Certificate of Merit",
                sections = listOf(
                    DocumentSection(
                        orientation = PageOrientation.LANDSCAPE,
                        pageColorHex = 0xFFFFFDF7,
                        pageBorder = PageBorderConfig(true, 0xFFC59B27, 4f)
                    )
                ),
                blocks = listOf(
                    p("CERTIFICATE OF ACHIEVEMENT", style = "Title", align = TextAlignMode.CENTER, bold = true, color = 0xFF8C6D1F),
                    p("THIS IS PROUDLY PRESENTED TO", align = TextAlignMode.CENTER, bold = true),
                    p("[RECIPIENT FULL NAME]", style = "Heading 1", align = TextAlignMode.CENTER, bold = true, color = 0xFF185ABD),
                    p("For outstanding dedication and excellence in the 2026 Annual Conference.", align = TextAlignMode.CENTER),
                    ShapeBlock(shapeType = ShapeType.SIGNATURE_LINE, text = "Authorized Director", widthPt = 220f, heightPt = 64f)
                )
            )
        },
        DocumentTemplateSpec(
            id = "tpl_book",
            title = "Book Manuscript",
            category = "Books",
            description = "A5 book chapter layout with drop cap & page numbers",
            accentColorHex = 0xFF4F46E5
        ) {
            OfficeDocument(
                title = "Novel Manuscript",
                sections = listOf(DocumentSection(pageSize = PageSize.A5, differentOddEven = true, headerText = "Chapter One — The Dawn")),
                blocks = listOf(
                    p("CHAPTER ONE", style = "Heading 2", align = TextAlignMode.CENTER, bold = true),
                    p("The River Beneath the Mist", style = "Title", align = TextAlignMode.CENTER),
                    p("Early morning fog drifted across the Padma river as the wooden ferry pushed off from the quiet embankment.", dropCap = true, align = TextAlignMode.JUSTIFY)
                )
            )
        },
        DocumentTemplateSpec(
            id = "tpl_magazine",
            title = "Magazine Feature",
            category = "Magazines",
            description = "Multi-column editorial spread with pull quote",
            accentColorHex = 0xFFB30B00
        ) {
            OfficeDocument(
                title = "Monthly Magazine",
                sections = listOf(DocumentSection(columns = 2, columnDivider = true, pageColorHex = 0xFFFAFAFA)),
                blocks = listOf(
                    p("TECH & CULTURE QUARTERLY", style = "Title", bold = true, color = 0xFFB30B00),
                    p("The Renaissance of Independent Publishing", style = "Heading 1", bold = true),
                    p("Independent writers and designers now command full desktop-grade layout power directly from portable devices.", align = TextAlignMode.JUSTIFY)
                )
            )
        },
        DocumentTemplateSpec(
            id = "tpl_newsletter",
            title = "Community Newsletter",
            category = "Newsletters",
            description = "Two-column bulletin with announcements",
            accentColorHex = 0xFF0078D4
        ) {
            OfficeDocument(
                title = "Monthly Newsletter",
                sections = listOf(DocumentSection(columns = 2)),
                blocks = listOf(
                    p("COMMUNITY BULLETIN — DEC 2026", style = "Heading 1", align = TextAlignMode.CENTER, bold = true, color = 0xFF185ABD),
                    p("Upcoming Events", style = "Heading 2", bold = true),
                    p("Annual Literary Fair begins December 15 at Central Hall.", listType = ListType.BULLET),
                    p("Open Typography Workshop for Bengali & English designers.", listType = ListType.BULLET)
                )
            )
        },
        DocumentTemplateSpec(
            id = "tpl_invoice",
            title = "Commercial Invoice",
            category = "Invoices",
            description = "Itemized billing invoice with auto-sum table",
            accentColorHex = 0xFF038387
        ) {
            OfficeDocument(
                title = "Invoice #INV-2026-088",
                blocks = listOf(
                    p("INVOICE", style = "Title", bold = true, color = 0xFF038387),
                    p("Invoice #: INV-2026-088   |   Date: 01 Dec 2026   |   Due: 15 Dec 2026", bold = true),
                    TableBlock(rows = listOf(
                        TableRow(cells = listOf(TableCell(text = "Item Description", bold = true, backgroundColorHex = 0xFFD0ECEC), TableCell(text = "Qty", bold = true, backgroundColorHex = 0xFFD0ECEC), TableCell(text = "Amount ($)", bold = true, backgroundColorHex = 0xFFD0ECEC))),
                        TableRow(cells = listOf(TableCell(text = "Document Suite License"), TableCell(text = "2"), TableCell(text = "240"))),
                        TableRow(cells = listOf(TableCell(text = "Custom Font Integration"), TableCell(text = "1"), TableCell(text = "150"))),
                        TableRow(cells = listOf(TableCell(text = "Total Due", bold = true), TableCell(text = ""), TableCell(text = "390", formula = "=SUM(ABOVE)", bold = true)))
                    ))
                )
            )
        },
        DocumentTemplateSpec(
            id = "tpl_minutes",
            title = "Meeting Minutes",
            category = "Meeting Minutes",
            description = "Structured agenda, attendees, and action items",
            accentColorHex = 0xFF498205
        ) {
            OfficeDocument(
                title = "Meeting Minutes",
                blocks = listOf(
                    p("MEETING MINUTES", style = "Heading 1", bold = true, color = 0xFF498205),
                    p("Date: Dec 1, 2026  |  Location: Boardroom A  |  Chair: Tariq Hasan"),
                    p("Action Items", style = "Heading 2", bold = true),
                    p("Finalize Q1 product roadmap by Friday.", listType = ListType.NUMBERED),
                    p("Distribute bilingual user manual to regional offices.", listType = ListType.NUMBERED)
                )
            )
        },
        DocumentTemplateSpec(
            id = "tpl_notes",
            title = "Personal Notes",
            category = "Personal Notes",
            description = "Clean everyday scratchpad & journal sheet",
            accentColorHex = 0xFF605E5C
        ) {
            OfficeDocument(
                title = "Personal Notes",
                blocks = listOf(
                    p("Daily Notes — December 1", style = "Heading 1", bold = true),
                    p("Key Ideas & Reminders:", style = "Heading 2"),
                    p("Review draft manuscript chapters.", listType = ListType.BULLET)
                )
            )
        }
    )

    private fun p(
        text: String,
        style: String = "Normal",
        align: TextAlignMode = TextAlignMode.LEFT,
        font: String = "Calibri",
        bold: Boolean = false,
        italic: Boolean = false,
        color: Long = 0xFF1A1A1A,
        listType: ListType = ListType.NONE,
        dropCap: Boolean = false,
        spaceBefore: Float = 0f,
        spaceAfter: Float = 8f
    ) = ParagraphBlock(
        styleName = style,
        alignment = align,
        listType = listType,
        dropCap = dropCap,
        spaceBeforePt = spaceBefore,
        spaceAfterPt = spaceAfter,
        runs = listOf(
            TextRun(
                text = text,
                fontFamily = font,
                fontSizePt = when (style) {
                    "Title" -> 22f
                    "Heading 1" -> 16f
                    "Heading 2" -> 14f
                    "Subtitle" -> 13f
                    else -> 12f
                },
                bold = bold,
                italic = italic,
                colorHex = color
            )
        )
    )
}
