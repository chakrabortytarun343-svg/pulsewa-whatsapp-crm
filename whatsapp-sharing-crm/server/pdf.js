import PDFDocument from 'pdfkit';

function rs(val) {
  const n = Number(val);
  const safe = Number.isFinite(n) ? n : 0;
  return `Rs. ${safe.toLocaleString('en-IN')}`;
}

function fmtDate(iso) {
  if (!iso) return new Date().toLocaleDateString('en-IN');
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return String(iso);
  return d.toLocaleDateString('en-IN', { day: '2-digit', month: 'short', year: 'numeric' });
}

export function generateReceiptPdf(institute, receipt) {
  return new Promise((resolve, reject) => {
    const doc = new PDFDocument({ size: 'A4', margin: 46 });
    const chunks = [];
    doc.on('data', (c) => chunks.push(c));
    doc.on('end', () => resolve(Buffer.concat(chunks)));
    doc.on('error', reject);

    const pageW = doc.page.width - 92;

    const issuerName = receipt.issuedByName || institute.teacherName || '';
    const issuerAddr = receipt.issuedByAddress || institute.address || '';
    const headerTitle = institute.name || issuerName || 'Tuition Classes';
    const subLine1 = institute.name ? issuerName : '';
    const subLine2 = [institute.phone, issuerAddr].filter(Boolean).join('  |  ');

    // Header band
    doc.rect(46, 42, pageW, 92).fill('#0B6E5B');
    doc.fillColor('#FFFFFF').font('Helvetica-Bold').fontSize(20)
      .text(headerTitle, 64, 58, { width: pageW - 190 });
    doc.font('Helvetica').fontSize(10.5);
    if (subLine1) doc.text(subLine1, 64, 86, { width: pageW - 190 });
    if (subLine2) doc.text(subLine2, 64, subLine1 ? 102 : 88, { width: pageW - 190 });

    // Badge
    doc.roundedRect(doc.page.width - 178, 60, 114, 52, 6).fill('#084F41');
    doc.fillColor('#E6F4F0').font('Helvetica-Bold').fontSize(9)
      .text(receipt.type === 'admission' ? 'ADMISSION RECEIPT' : 'FEE RECEIPT', doc.page.width - 172, 70, { width: 102, align: 'center' });
    doc.fillColor('#FFFFFF').font('Helvetica-Bold').fontSize(11)
      .text(receipt.receiptNo || 'RCP', doc.page.width - 172, 88, { width: 102, align: 'center' });

    // Meta row
    const topY = 148;
    doc.fillColor('#111B21').font('Helvetica-Bold').fontSize(13)
      .text(receipt.type === 'admission' ? 'Admission Confirmed — Official Receipt' : 'Tuition Fee Payment Receipt', 46, topY);
    doc.fillColor('#667781').font('Helvetica').fontSize(10)
      .text(`Date: ${fmtDate(receipt.createdAt)}`, 46, topY + 2, { width: pageW, align: 'right' });

    // Student Info Box
    const boxY = topY + 28;
    doc.roundedRect(46, boxY, pageW, 84, 6).fillAndStroke('#F4F6F4', '#E3E7E3');
    doc.fillColor('#667781').font('Helvetica-Bold').fontSize(9);
    doc.text('STUDENT NAME', 62, boxY + 14);
    doc.text('ROLL NO.', 260, boxY + 14);
    doc.text('BATCH / CLASS', 385, boxY + 14);
    doc.text('PARENT / GUARDIAN', 62, boxY + 48);
    doc.text('WHATSAPP NUMBER', 260, boxY + 48);
    doc.text('PAYMENT MODE', 385, boxY + 48);

    doc.fillColor('#111B21').font('Helvetica-Bold').fontSize(11);
    doc.text(receipt.studentName || '-', 62, boxY + 26, { width: 190 });
    doc.text(receipt.rollNo || '-', 260, boxY + 26, { width: 115 });
    doc.text(receipt.batchName || '-', 385, boxY + 26, { width: 150 });
    doc.font('Helvetica').fontSize(10.5);
    doc.text(receipt.parentName || '-', 62, boxY + 60, { width: 190 });
    doc.text(receipt.parentPhone || '-', 260, boxY + 60, { width: 115 });
    doc.text(receipt.paymentMode || 'UPI', 385, boxY + 60, { width: 150 });

    // Fee Breakdown Table
    let y = boxY + 110;
    doc.rect(46, y, pageW, 28).fill('#111B21');
    doc.fillColor('#FFFFFF').font('Helvetica-Bold').fontSize(10);
    doc.text('DESCRIPTION', 62, y + 9);
    doc.text('AMOUNT', 46, y + 9, { width: pageW - 18, align: 'right' });
    y += 28;

    const rows = [];
    if (Number(receipt.admissionFee || 0) > 0) {
      rows.push(['One-Time Admission & Registration Fee', rs(receipt.admissionFee)]);
    }
    if (Number(receipt.tuitionFee || 0) > 0) {
      rows.push([
        receipt.type === 'admission' ? `First Month Tuition Fee (${receipt.batchName})` : `Tuition Fee (${receipt.batchName})`,
        rs(receipt.tuitionFee),
      ]);
    }
    if (!rows.length) {
      rows.push(['Tuition Fee', rs(receipt.totalFee || receipt.amountPaid)]);
    }

    rows.forEach(([desc, amt], idx) => {
      doc.rect(46, y, pageW, 30).fill(idx % 2 === 0 ? '#FFFFFF' : '#F8FAF8');
      doc.moveTo(46, y + 30).lineTo(46 + pageW, y + 30).strokeColor('#E3E7E3').stroke();
      doc.fillColor('#111B21').font('Helvetica').fontSize(10.5).text(desc, 62, y + 9, { width: 340 });
      doc.font('Helvetica-Bold').text(amt, 46, y + 9, { width: pageW - 18, align: 'right' });
      y += 30;
    });

    // Totals block
    y += 14;
    const sumX = 46 + pageW - 230;
    doc.roundedRect(sumX, y, 230, 88, 6).fillAndStroke('#F4F6F4', '#E3E7E3');
    doc.fillColor('#3B4A54').font('Helvetica').fontSize(10);
    doc.text('Total Fee', sumX + 14, y + 14);
    doc.text(rs(receipt.totalFee), sumX + 14, y + 14, { width: 202, align: 'right' });

    doc.fillColor('#008069').font('Helvetica-Bold').fontSize(11);
    doc.text('Amount Paid', sumX + 14, y + 36);
    doc.text(rs(receipt.amountPaid), sumX + 14, y + 36, { width: 202, align: 'right' });

    const due = Number(receipt.balanceDue || 0);
    doc.fillColor(due > 0 ? '#C62828' : '#15803D').font('Helvetica-Bold').fontSize(11);
    doc.text('Balance Due', sumX + 14, y + 60);
    doc.text(rs(due), sumX + 14, y + 60, { width: 202, align: 'right' });

    // Status stamp
    doc.roundedRect(46, y + 14, 155, 52, 6)
      .fillAndStroke(due === 0 ? '#E6F4F0' : '#FEF3C7', due === 0 ? '#008069' : '#D97706');
    doc.fillColor(due === 0 ? '#008069' : '#B45309').font('Helvetica-Bold').fontSize(13)
      .text(due === 0 ? 'PAID IN FULL' : 'PARTIAL PAID', 46, y + 28, { width: 155, align: 'center' });
    doc.font('Helvetica').fontSize(8.5)
      .text(institute.upiId ? `UPI: ${institute.upiId}` : 'Thank you!', 46, y + 46, { width: 155, align: 'center' });

    if (receipt.notes) {
      doc.fillColor('#667781').font('Helvetica-Oblique').fontSize(9.5)
        .text(`Note: ${receipt.notes}`, 46, y + 110, { width: pageW });
    }

    // Signature footer (uses normal account signature, name & address)
    const sigY = y + 178;
    const sigBoxX = 46 + pageW - 190;
    const sigData = String(receipt.issuedBySignature || '').trim();
    if (sigData.startsWith('data:image/')) {
      const b64 = sigData.split(',')[1];
      if (b64) {
        try {
          const imgBuf = Buffer.from(b64, 'base64');
          doc.image(imgBuf, sigBoxX + 15, sigY - 58, { fit: [160, 52], align: 'center', valign: 'bottom' });
        } catch {
          // Ignore malformed/unsupported image format gracefully (e.g. WebP in pdfkit)
        }
      }
    }
    doc.moveTo(sigBoxX, sigY).lineTo(sigBoxX + 190, sigY).strokeColor('#94A3B8').stroke();
    doc.fillColor('#3B4A54').font('Helvetica-Bold').fontSize(9.5)
      .text('Authorized Signature', sigBoxX, sigY + 6, { width: 190, align: 'center' });
    doc.fillColor('#111B21').font('Helvetica-Bold').fontSize(9.5)
      .text(issuerName || institute.name || '', sigBoxX, sigY + 20, { width: 190, align: 'center' });
    if (issuerAddr) {
      doc.fillColor('#667781').font('Helvetica').fontSize(8)
        .text(issuerAddr, sigBoxX, sigY + 33, { width: 190, align: 'center' });
    }

    doc.fillColor('#94A3B8').fontSize(8)
      .text('Generated by PulseWA Tuition CRM · Computer-generated receipt', 46, doc.page.height - 54, { width: pageW, align: 'center' });

    doc.end();
  });
}

export function generateStudentsRosterPdf(institute, students, batchLabel = 'All Batches') {
  return new Promise((resolve, reject) => {
    const doc = new PDFDocument({ size: 'A4', margin: 38 });
    const chunks = [];
    doc.on('data', (c) => chunks.push(c));
    doc.on('end', () => resolve(Buffer.concat(chunks)));
    doc.on('error', reject);

    const pageW = doc.page.width - 76;
    const totalDue = students.reduce((s, x) => s + Number(x.feesDue || 0), 0);
    const totalMonthly = students.reduce((s, x) => s + Number(x.monthlyFee || 0), 0);
    const dueStudents = students.filter((x) => Number(x.feesDue || 0) > 0).length;

    // Header
    doc.rect(38, 34, pageW, 64).fill('#008069');
    doc.fillColor('#FFFFFF').font('Helvetica-Bold').fontSize(17)
      .text(institute.name || 'Tuition Classes', 52, 46);
    doc.font('Helvetica').fontSize(9.5)
      .text(`Existing Students Roster · ${batchLabel}`, 52, 69);
    doc.text(`Generated: ${fmtDate(new Date().toISOString())}`, 38, 56, { width: pageW - 14, align: 'right' });

    // Summary row
    let y = 112;
    const cardW = (pageW - 24) / 4;
    const cards = [
      ['Total Students', String(students.length)],
      ['Monthly Fee Total', rs(totalMonthly)],
      ['Students w/ Due', String(dueStudents)],
      ['Total Fees Due', rs(totalDue)],
    ];
    cards.forEach(([label, val], i) => {
      const cx = 38 + i * (cardW + 8);
      doc.roundedRect(cx, y, cardW, 44, 5).fillAndStroke('#F4F6F4', '#E3E7E3');
      doc.fillColor('#667781').font('Helvetica').fontSize(8).text(label, cx + 10, y + 9);
      doc.fillColor('#111B21').font('Helvetica-Bold').fontSize(11.5).text(val, cx + 10, y + 22);
    });

    y += 58;

    const cols = [
      { label: 'ROLL', x: 38, w: 54 },
      { label: 'STUDENT', x: 92, w: 105 },
      { label: 'PARENT & PHONE', x: 197, w: 122 },
      { label: 'BATCH', x: 319, w: 86 },
      { label: 'FEE/MO', x: 405, w: 56 },
      { label: 'DUE', x: 461, w: 54 },
      { label: 'STATUS', x: 515, w: 42 },
    ];

    function drawTableHeader() {
      doc.rect(38, y, pageW, 24).fill('#111B21');
      doc.fillColor('#FFFFFF').font('Helvetica-Bold').fontSize(8);
      cols.forEach((c) => doc.text(c.label, c.x + 4, y + 8, { width: c.w - 6 }));
      y += 24;
    }

    drawTableHeader();

    students.forEach((s, idx) => {
      if (y > doc.page.height - 72) {
        doc.addPage();
        y = 42;
        drawTableHeader();
      }
      const rowH = 30;
      doc.rect(38, y, pageW, rowH).fill(idx % 2 === 0 ? '#FFFFFF' : '#F8FAF8');
      doc.moveTo(38, y + rowH).lineTo(38 + pageW, y + rowH).strokeColor('#E3E7E3').stroke();

      doc.fillColor('#111B21').font('Helvetica-Bold').fontSize(8.2);
      doc.text(s.rollNo || '-', cols[0].x + 4, y + 10, { width: cols[0].w - 6 });
      doc.font('Helvetica-Bold').text(s.studentName || '-', cols[1].x + 4, y + 10, { width: cols[1].w - 6, height: 14, ellipsis: true });
      doc.font('Helvetica').fontSize(7.8);
      doc.text(`${s.parentName || '-'}\n${s.parentPhone || ''}`, cols[2].x + 4, y + 6, { width: cols[2].w - 6 });
      doc.text(s.batchName || '-', cols[3].x + 4, y + 10, { width: cols[3].w - 6, height: 14, ellipsis: true });
      doc.text(rs(s.monthlyFee), cols[4].x + 4, y + 10, { width: cols[4].w - 6 });

      const due = Number(s.feesDue || 0);
      doc.fillColor(due > 0 ? '#C62828' : '#15803D').font('Helvetica-Bold');
      doc.text(rs(due), cols[5].x + 4, y + 10, { width: cols[5].w - 6 });
      doc.text(due === 0 ? 'PAID' : 'DUE', cols[6].x + 4, y + 10, { width: cols[6].w - 4 });

      y += rowH;
    });

    if (!students.length) {
      doc.fillColor('#667781').font('Helvetica').fontSize(10)
        .text('No students found for this batch filter.', 38, y + 20, { width: pageW, align: 'center' });
    }

    doc.fillColor('#94A3B8').fontSize(8)
      .text(`Generated by PulseWA Tuition CRM · ${institute.teacherName || ''}`, 38, doc.page.height - 32, { width: pageW, align: 'center' });

    doc.end();
  });
}
