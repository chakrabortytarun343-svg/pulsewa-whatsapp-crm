import fs from 'node:fs/promises';
import path from 'node:path';
import crypto from 'node:crypto';

const DATA_DIR = path.resolve(process.cwd(), 'data');
const TUITION_PATH = path.join(DATA_DIR, 'tuition-store.json');

function makeId(prefix) {
  return `${prefix}_${crypto.randomBytes(4).toString('hex')}`;
}

function isoDateOffset(days) {
  const d = new Date();
  d.setDate(d.getDate() + days);
  return d.toISOString().slice(0, 10);
}

function safeNonNeg(val, fallback = 0) {
  const n = Number(val);
  return Number.isFinite(n) && n >= 0 ? Math.round(n) : fallback;
}

function createSeedData() {
  return {
    version: 2,
    institute: {
      name: '',
      teacherName: '',
      phone: '',
      address: '',
      upiId: '',
      receiptCounter: 1001,
      rollCounter: 101,
    },
    classFees: [],
    batches: [],
    students: [],
    receipts: [],
    exams: [],
  };
}

let tState = null;
let writeQueue = Promise.resolve();

async function persist() {
  await fs.mkdir(DATA_DIR, { recursive: true, mode: 0o700 });
  try { await fs.chmod(DATA_DIR, 0o700); } catch {}
  const tmp = `${TUITION_PATH}.tmp`;
  const payload = JSON.stringify(tState, null, 2);
  writeQueue = writeQueue.then(async () => {
    await fs.writeFile(tmp, payload, { encoding: 'utf8', mode: 0o600 });
    await fs.rename(tmp, TUITION_PATH);
    try { await fs.chmod(TUITION_PATH, 0o600); } catch {}
  });
  return writeQueue;
}

export async function initTuitionStore() {
  await fs.mkdir(DATA_DIR, { recursive: true, mode: 0o700 });
  try {
    const raw = await fs.readFile(TUITION_PATH, 'utf8');
    tState = JSON.parse(raw);
    if (!tState.institute) tState.institute = createSeedData().institute;
    if (!Array.isArray(tState.classFees)) tState.classFees = [];
    if (!Array.isArray(tState.batches)) tState.batches = [];
    if (!Array.isArray(tState.students)) tState.students = [];
    if (!Array.isArray(tState.receipts)) tState.receipts = [];
    if (!Array.isArray(tState.exams)) tState.exams = [];

    // Strip known pre-seeded sample records when migrating from v1
    if ((tState.version || 1) < 2) {
      const sampleBatches = new Set(['batch_10m', 'batch_12p', 'batch_9s']);
      const sampleStudents = new Set(['stu_101', 'stu_102', 'stu_103', 'stu_104', 'stu_105', 'stu_106']);
      const sampleReceipts = new Set(['rcp_1001', 'rcp_1003']);
      const sampleExams = new Set(['ex_01', 'ex_02', 'ex_03']);
      tState.batches = tState.batches.filter((b) => !sampleBatches.has(b.id));
      tState.students = tState.students.filter((s) => !sampleStudents.has(s.id));
      tState.receipts = tState.receipts.filter((r) => !sampleReceipts.has(r.id));
      tState.exams = tState.exams.filter((e) => !sampleExams.has(e.id));
      if (tState.institute.name === 'BrightMinds Tuition Classes') {
        tState.institute = createSeedData().institute;
      }
      tState.version = 2;
      await persist();
    }
  } catch {
    tState = createSeedData();
    await persist();
  }
  return tState;
}

export function getTuitionSnapshot() {
  const batchesById = new Map(tState.batches.map((b) => [b.id, b]));
  const students = tState.students.map((s) => ({
    ...s,
    batchName: batchesById.get(s.batchId)?.name || s.className || 'Unassigned',
    groupLink: batchesById.get(s.batchId)?.groupLink || '',
  }));
  const totalDue = students.reduce((sum, s) => sum + Number(s.feesDue || 0), 0);
  const dueCount = students.filter((s) => Number(s.feesDue || 0) > 0).length;
  const paidCount = students.length - dueCount;
  const monthlyExpected = students.reduce((sum, s) => sum + Number(s.monthlyFee || 0), 0);

  return {
    institute: tState.institute,
    classFees: tState.classFees || [],
    batches: tState.batches,
    students,
    receipts: tState.receipts,
    exams: tState.exams,
    summary: {
      totalStudents: students.length,
      dueCount,
      paidCount,
      totalDue,
      monthlyExpected,
      totalReceipts: tState.receipts.length,
      upcomingExams: tState.exams.length,
      totalBatches: tState.batches.length,
      totalClassFees: (tState.classFees || []).length,
    },
  };
}

export function getInstitute() {
  return tState.institute;
}

export async function updateInstitute(patch = {}) {
  const allowed = ['name', 'teacherName', 'phone', 'address', 'upiId'];
  for (const key of allowed) {
    if (patch[key] !== undefined) {
      tState.institute[key] = String(patch[key] || '').trim();
    }
  }
  await persist();
  return tState.institute;
}

// Class-wise Tuition Fee & Subject CRUD
export function listClassFees() {
  return tState.classFees || [];
}

export function findClassFee(id) {
  return (tState.classFees || []).find((c) => c.id === id) || null;
}

export async function saveClassFee(data = {}, owner = null) {
  const className = String(data.className || '').trim();
  const subject = String(data.subject || '').trim();
  if (!className || !subject) {
    throw new Error('Class name and subject are required.');
  }
  const monthlyFee = safeNonNeg(data.monthlyFee, 0);
  const admissionFee = safeNonNeg(data.admissionFee, 0);

  if (data.id) {
    const idx = (tState.classFees || []).findIndex((c) => c.id === data.id);
    if (idx >= 0) {
      tState.classFees[idx] = {
        ...tState.classFees[idx],
        className,
        subject,
        monthlyFee,
        admissionFee,
        notes: String(data.notes ?? tState.classFees[idx].notes ?? '').trim(),
      };
      await persist();
      return tState.classFees[idx];
    }
  }

  if (!Array.isArray(tState.classFees)) tState.classFees = [];
  const item = {
    id: makeId('cfee'),
    className,
    subject,
    monthlyFee,
    admissionFee,
    notes: String(data.notes || '').trim(),
    ownerId: owner?.id || '',
    ownerName: owner?.displayName || owner?.username || '',
    createdAt: new Date().toISOString(),
  };
  tState.classFees.unshift(item);
  await persist();
  return item;
}

export async function deleteClassFee(id) {
  tState.classFees = (tState.classFees || []).filter((c) => c.id !== id);
  await persist();
  return true;
}

export function findBatch(batchId) {
  return tState.batches.find((b) => b.id === batchId) || null;
}

export async function saveBatch(batch) {
  if (batch.id) {
    const idx = tState.batches.findIndex((b) => b.id === batch.id);
    if (idx >= 0) {
      tState.batches[idx] = {
        ...tState.batches[idx],
        name: batch.name !== undefined ? String(batch.name).trim() : tState.batches[idx].name,
        subject: batch.subject !== undefined ? String(batch.subject).trim() : tState.batches[idx].subject,
        schedule: batch.schedule !== undefined ? String(batch.schedule).trim() : tState.batches[idx].schedule,
        monthlyFee: batch.monthlyFee !== undefined ? safeNonNeg(batch.monthlyFee, 0) : tState.batches[idx].monthlyFee,
        groupLink: batch.groupLink !== undefined ? String(batch.groupLink).trim() : tState.batches[idx].groupLink,
      };
      await persist();
      return tState.batches[idx];
    }
  }
  const created = {
    id: makeId('batch'),
    name: String(batch.name || 'New Batch').trim(),
    subject: String(batch.subject || '').trim(),
    schedule: String(batch.schedule || '').trim(),
    monthlyFee: safeNonNeg(batch.monthlyFee, 0),
    groupLink: String(batch.groupLink || '').trim(),
  };
  tState.batches.push(created);
  await persist();
  return created;
}

export async function deleteBatch(batchId) {
  tState.batches = tState.batches.filter((b) => b.id !== batchId);
  const fallbackId = tState.batches[0]?.id || '';
  for (const s of tState.students) {
    if (s.batchId === batchId) s.batchId = fallbackId;
  }
  await persist();
  return true;
}

export function findStudent(studentId) {
  const s = tState.students.find((x) => x.id === studentId);
  if (!s) return null;
  const b = findBatch(s.batchId);
  return { ...s, batchName: b?.name || s.className || 'Unassigned', groupLink: b?.groupLink || '' };
}

export function findReceipt(receiptId) {
  return tState.receipts.find((r) => r.id === receiptId || r.receiptNo === receiptId) || null;
}

export function getStudentsForBatch(batchId) {
  const all = getTuitionSnapshot().students;
  if (!batchId || batchId === 'all') return all;
  return all.filter((s) => s.batchId === batchId);
}

export async function admitStudent(data = {}, issuer = null) {
  const studentName = String(data.studentName || '').trim();
  const parentPhone = String(data.parentPhone || '').trim();
  if (!studentName || !parentPhone) {
    throw new Error('Student name and parent WhatsApp phone are required.');
  }
  if (parentPhone.replace(/\D/g, '').length < 8) {
    throw new Error('Enter a valid parent WhatsApp phone number (at least 8 digits).');
  }

  const batch = findBatch(data.batchId) || null;
  const classFee = data.classFeeId ? findClassFee(data.classFeeId) : null;
  const admissionFee = safeNonNeg(data.admissionFee, classFee?.admissionFee ?? 0);
  const monthlyFee = safeNonNeg(data.monthlyFee, classFee?.monthlyFee ?? batch?.monthlyFee ?? 0);
  const totalFee = admissionFee + monthlyFee;
  const amountPaid = safeNonNeg(data.amountPaid, 0);
  const balanceDue = Math.max(0, totalFee - amountPaid);

  const rollNo = `ST-${tState.institute.rollCounter++}`;
  const receiptNo = `RCP-${new Date().getFullYear()}-${tState.institute.receiptCounter++}`;
  const nowIso = new Date().toISOString();
  const classLabel = classFee
    ? classFee.className
    : (String(data.className || '').trim() || batch?.name || 'General');
  const subjectLabel = String(data.subject || '').trim()
    || classFee?.subject
    || batch?.subject
    || '';

  const student = {
    id: makeId('stu'),
    rollNo,
    studentName,
    parentName: String(data.parentName || '').trim(),
    parentPhone,
    studentPhone: String(data.studentPhone || '').trim(),
    batchId: batch?.id || '',
    classFeeId: classFee?.id || '',
    className: classLabel,
    subject: subjectLabel,
    monthlyFee,
    admissionFee,
    totalPaid: amountPaid,
    feesDue: balanceDue,
    dueDate: data.dueDate || isoDateOffset(balanceDue > 0 ? 7 : 30),
    status: balanceDue === 0 ? 'paid' : (amountPaid > 0 ? 'partial' : 'due'),
    joinedAt: data.joinedAt || nowIso.slice(0, 10),
    lastPaymentMode: String(data.paymentMode || 'UPI').trim(),
    receiptNo,
    notes: String(data.notes || '').trim(),
  };

  const receipt = {
    id: makeId('rcp'),
    receiptNo,
    type: 'admission',
    studentId: student.id,
    studentName: student.studentName,
    parentName: student.parentName,
    parentPhone: student.parentPhone,
    rollNo: student.rollNo,
    batchId: batch?.id || '',
    batchName: classLabel,
    subject: subjectLabel,
    admissionFee,
    tuitionFee: monthlyFee,
    totalFee,
    amountPaid,
    balanceDue,
    paymentMode: student.lastPaymentMode,
    notes: student.notes || 'Admission registration & first month fee',
    issuedById: issuer?.id || '',
    issuedByName: issuer?.displayName || issuer?.username || '',
    issuedByUsername: issuer?.username || '',
    issuedByAddress: issuer?.address || '',
    issuedBySignature: issuer?.signatureDataUrl || '',
    createdAt: nowIso,
  };

  tState.students.unshift(student);
  tState.receipts.unshift(receipt);
  await persist();

  return {
    student: { ...student, batchName: classLabel, groupLink: batch?.groupLink || '' },
    receipt,
    batch,
  };
}

export async function updateStudent(studentId, patch = {}) {
  const s = tState.students.find((x) => x.id === studentId);
  if (!s) throw new Error('Student not found.');
  if (patch.studentName !== undefined) s.studentName = String(patch.studentName).trim() || s.studentName;
  if (patch.parentName !== undefined) s.parentName = String(patch.parentName).trim();
  if (patch.parentPhone !== undefined) {
    const clean = String(patch.parentPhone).trim();
    if (clean.replace(/\D/g, '').length < 8) throw new Error('Invalid parent phone number.');
    s.parentPhone = clean;
  }
  if (patch.studentPhone !== undefined) s.studentPhone = String(patch.studentPhone).trim();
  if (patch.batchId !== undefined) s.batchId = String(patch.batchId);
  if (patch.monthlyFee !== undefined) s.monthlyFee = safeNonNeg(patch.monthlyFee, s.monthlyFee);
  if (patch.feesDue !== undefined) s.feesDue = safeNonNeg(patch.feesDue, s.feesDue);
  if (patch.dueDate !== undefined) s.dueDate = String(patch.dueDate).trim() || s.dueDate;
  if (patch.notes !== undefined) s.notes = String(patch.notes).trim();
  s.status = s.feesDue === 0 ? 'paid' : (s.totalPaid > 0 && s.feesDue < s.monthlyFee ? 'partial' : 'due');
  await persist();
  return findStudent(s.id);
}

export async function recordFeePayment(studentId, { amountPaid, paymentMode = 'UPI', notes = '', addMonthlyCycle = false } = {}, issuer = null) {
  const s = tState.students.find((x) => x.id === studentId);
  if (!s) throw new Error('Student not found.');
  const batch = findBatch(s.batchId);

  const cycleFee = addMonthlyCycle ? safeNonNeg(s.monthlyFee, 0) : 0;
  const previousDue = safeNonNeg(s.feesDue, 0) + cycleFee;
  const paidNow = safeNonNeg(amountPaid, previousDue);
  if (paidNow <= 0) throw new Error('Enter a payment amount greater than 0.');

  const balanceDue = Math.max(0, previousDue - paidNow);
  const receiptNo = `RCP-${new Date().getFullYear()}-${tState.institute.receiptCounter++}`;
  const batchLabel = batch?.name || s.className || 'General';

  s.totalPaid = safeNonNeg(s.totalPaid, 0) + paidNow;
  s.feesDue = balanceDue;
  s.status = balanceDue === 0 ? 'paid' : 'partial';
  s.lastPaymentMode = String(paymentMode || 'UPI').trim();
  s.receiptNo = receiptNo;
  if (balanceDue === 0) s.dueDate = isoDateOffset(30);

  const receipt = {
    id: makeId('rcp'),
    receiptNo,
    type: 'fee_payment',
    studentId: s.id,
    studentName: s.studentName,
    parentName: s.parentName,
    parentPhone: s.parentPhone,
    rollNo: s.rollNo,
    batchId: s.batchId,
    batchName: batchLabel,
    admissionFee: 0,
    tuitionFee: previousDue,
    totalFee: previousDue,
    amountPaid: paidNow,
    balanceDue,
    paymentMode: s.lastPaymentMode,
    notes: String(notes || 'Tuition fee payment received').trim(),
    issuedById: issuer?.id || '',
    issuedByName: issuer?.displayName || issuer?.username || '',
    issuedByUsername: issuer?.username || '',
    issuedByAddress: issuer?.address || '',
    issuedBySignature: issuer?.signatureDataUrl || '',
    createdAt: new Date().toISOString(),
  };

  tState.receipts.unshift(receipt);
  await persist();
  return { student: { ...s, batchName: batchLabel, groupLink: batch?.groupLink || '' }, receipt };
}

export async function addMonthlyFeeDue(batchId = 'all') {
  let count = 0;
  for (const s of tState.students) {
    if (batchId !== 'all' && s.batchId !== batchId) continue;
    const fee = safeNonNeg(s.monthlyFee, 0);
    if (fee <= 0) continue;
    s.feesDue = safeNonNeg(s.feesDue, 0) + fee;
    s.status = s.feesDue > 0 ? (s.totalPaid > 0 && s.feesDue < fee ? 'partial' : 'due') : 'paid';
    s.dueDate = isoDateOffset(7);
    count += 1;
  }
  await persist();
  return count;
}

export async function deleteStudent(studentId) {
  tState.students = tState.students.filter((s) => s.id !== studentId);
  await persist();
  return true;
}

export async function createExam(data = {}) {
  if (!String(data.title || '').trim()) throw new Error('Exam title is required.');
  const exam = {
    id: makeId('ex'),
    title: String(data.title).trim(),
    batchId: data.batchId || 'all',
    subject: String(data.subject || '').trim(),
    date: data.date || isoDateOffset(7),
    time: String(data.time || '5:00 PM').trim(),
    room: String(data.room || '').trim(),
    syllabus: String(data.syllabus || '').trim(),
    maxMarks: Math.max(1, safeNonNeg(data.maxMarks, 50)),
    alertSentCount: 0,
    createdAt: new Date().toISOString(),
  };
  tState.exams.unshift(exam);
  await persist();
  return exam;
}

export async function updateExam(examId, patch = {}) {
  const ex = tState.exams.find((e) => e.id === examId);
  if (!ex) throw new Error('Exam not found.');
  if (patch.title !== undefined) ex.title = String(patch.title).trim() || ex.title;
  if (patch.batchId !== undefined) ex.batchId = String(patch.batchId || 'all');
  if (patch.subject !== undefined) ex.subject = String(patch.subject).trim();
  if (patch.date !== undefined) ex.date = String(patch.date).trim() || ex.date;
  if (patch.time !== undefined) ex.time = String(patch.time).trim();
  if (patch.room !== undefined) ex.room = String(patch.room).trim();
  if (patch.syllabus !== undefined) ex.syllabus = String(patch.syllabus).trim();
  if (patch.maxMarks !== undefined) ex.maxMarks = Math.max(1, safeNonNeg(patch.maxMarks, ex.maxMarks));
  await persist();
  return ex;
}

export async function recordExamAlertSent(examId, count = 1) {
  const ex = tState.exams.find((e) => e.id === examId);
  if (!ex) return null;
  ex.alertSentCount = safeNonNeg(ex.alertSentCount, 0) + safeNonNeg(count, 1);
  await persist();
  return ex;
}

export async function deleteExam(examId) {
  tState.exams = tState.exams.filter((e) => e.id !== examId);
  await persist();
  return true;
}
