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

function createSeedData() {
  const batches = [
    {
      id: 'batch_10m',
      name: 'Class 10 Maths',
      subject: 'Mathematics (CBSE)',
      schedule: 'Mon / Wed / Fri · 5:00 PM',
      monthlyFee: 2000,
      groupLink: 'https://chat.whatsapp.com/InviteClass10Maths',
    },
    {
      id: 'batch_12p',
      name: 'Class 12 Physics',
      subject: 'Physics (Board + JEE)',
      schedule: 'Tue / Thu / Sat · 6:00 PM',
      monthlyFee: 3200,
      groupLink: 'https://chat.whatsapp.com/InviteClass12Physics',
    },
    {
      id: 'batch_9s',
      name: 'Class 9 Science',
      subject: 'Science (Foundation)',
      schedule: 'Mon / Wed / Fri · 3:30 PM',
      monthlyFee: 1800,
      groupLink: 'https://chat.whatsapp.com/InviteClass9Science',
    },
  ];

  const students = [
    {
      id: 'stu_101',
      rollNo: 'BM-101',
      studentName: 'Riya Deshmukh',
      parentName: 'Suresh Deshmukh',
      parentPhone: '+91 98201 44510',
      studentPhone: '+91 98201 44511',
      batchId: 'batch_10m',
      monthlyFee: 2000,
      admissionFee: 500,
      totalPaid: 2500,
      feesDue: 0,
      dueDate: isoDateOffset(20),
      status: 'paid',
      joinedAt: isoDateOffset(-45),
      lastPaymentMode: 'UPI',
      receiptNo: 'RCP-2026-1001',
      notes: 'Strong in Algebra; needs extra Trigonometry practice.',
    },
    {
      id: 'stu_102',
      rollNo: 'BM-102',
      studentName: 'Aditya Kulkarni',
      parentName: 'Meena Kulkarni',
      parentPhone: '+91 98112 77820',
      studentPhone: '',
      batchId: 'batch_10m',
      monthlyFee: 2000,
      admissionFee: 500,
      totalPaid: 500,
      feesDue: 2000,
      dueDate: isoDateOffset(-3),
      status: 'due',
      joinedAt: isoDateOffset(-35),
      lastPaymentMode: 'Cash',
      receiptNo: 'RCP-2026-1002',
      notes: 'December monthly fee overdue.',
    },
    {
      id: 'stu_103',
      rollNo: 'BM-103',
      studentName: 'Tanvi Joshi',
      parentName: 'Prakash Joshi',
      parentPhone: '+91 99004 22190',
      studentPhone: '+91 99004 22191',
      batchId: 'batch_12p',
      monthlyFee: 3200,
      admissionFee: 1000,
      totalPaid: 2600,
      feesDue: 1600,
      dueDate: isoDateOffset(2),
      status: 'partial',
      joinedAt: isoDateOffset(-30),
      lastPaymentMode: 'UPI',
      receiptNo: 'RCP-2026-1003',
      notes: 'Balance ₹1,600 promised by Saturday.',
    },
    {
      id: 'stu_104',
      rollNo: 'BM-104',
      studentName: 'Karthik Nair',
      parentName: 'Vijay Nair',
      parentPhone: '+91 97654 88102',
      studentPhone: '+91 97654 88103',
      batchId: 'batch_12p',
      monthlyFee: 3200,
      admissionFee: 1000,
      totalPaid: 4200,
      feesDue: 0,
      dueDate: isoDateOffset(25),
      status: 'paid',
      joinedAt: isoDateOffset(-22),
      lastPaymentMode: 'Bank Transfer',
      receiptNo: 'RCP-2026-1004',
      notes: 'Preparing for JEE Main.',
    },
    {
      id: 'stu_105',
      rollNo: 'BM-105',
      studentName: 'Ishaan Verma',
      parentName: 'Nitin Verma',
      parentPhone: '+91 98456 33219',
      studentPhone: '',
      batchId: 'batch_9s',
      monthlyFee: 1800,
      admissionFee: 500,
      totalPaid: 500,
      feesDue: 1800,
      dueDate: isoDateOffset(-1),
      status: 'due',
      joinedAt: isoDateOffset(-19),
      lastPaymentMode: 'Cash',
      receiptNo: 'RCP-2026-1005',
      notes: 'Send fee reminder to father on WhatsApp.',
    },
    {
      id: 'stu_106',
      rollNo: 'BM-106',
      studentName: 'Diya Chatterjee',
      parentName: 'Ananya Chatterjee',
      parentPhone: '+91 98300 66541',
      studentPhone: '',
      batchId: 'batch_9s',
      monthlyFee: 1800,
      admissionFee: 500,
      totalPaid: 2300,
      feesDue: 0,
      dueDate: isoDateOffset(18),
      status: 'paid',
      joinedAt: isoDateOffset(-14),
      lastPaymentMode: 'UPI',
      receiptNo: 'RCP-2026-1006',
      notes: 'Consistent top scorer in weekly quizzes.',
    },
  ];

  const receipts = [
    {
      id: 'rcp_1001',
      receiptNo: 'RCP-2026-1001',
      type: 'admission',
      studentId: 'stu_101',
      studentName: 'Riya Deshmukh',
      parentName: 'Suresh Deshmukh',
      parentPhone: '+91 98201 44510',
      rollNo: 'BM-101',
      batchId: 'batch_10m',
      batchName: 'Class 10 Maths',
      admissionFee: 500,
      tuitionFee: 2000,
      totalFee: 2500,
      amountPaid: 2500,
      balanceDue: 0,
      paymentMode: 'UPI',
      notes: 'Admission confirmed + first month tuition paid',
      createdAt: new Date(Date.now() - 45 * 86400000).toISOString(),
    },
    {
      id: 'rcp_1003',
      receiptNo: 'RCP-2026-1003',
      type: 'admission',
      studentId: 'stu_103',
      studentName: 'Tanvi Joshi',
      parentName: 'Prakash Joshi',
      parentPhone: '+91 99004 22190',
      rollNo: 'BM-103',
      batchId: 'batch_12p',
      batchName: 'Class 12 Physics',
      admissionFee: 1000,
      tuitionFee: 3200,
      totalFee: 4200,
      amountPaid: 2600,
      balanceDue: 1600,
      paymentMode: 'UPI',
      notes: 'Partial admission payment received',
      createdAt: new Date(Date.now() - 30 * 86400000).toISOString(),
    },
  ];

  const exams = [
    {
      id: 'ex_01',
      title: 'Trigonometry & Quadratics Unit Test',
      batchId: 'batch_10m',
      subject: 'Mathematics',
      date: isoDateOffset(4),
      time: '5:00 PM – 6:30 PM',
      room: 'Hall A',
      syllabus: 'Ch 4 Quadratic Equations, Ch 8 Introduction to Trigonometry',
      maxMarks: 40,
      alertSentCount: 0,
      createdAt: new Date().toISOString(),
    },
    {
      id: 'ex_02',
      title: 'Electrostatics Mock Test',
      batchId: 'batch_12p',
      subject: 'Physics',
      date: isoDateOffset(6),
      time: '6:00 PM – 8:00 PM',
      room: 'Room 201',
      syllabus: 'Electric Charges, Gauss Law, Capacitance numericals',
      maxMarks: 70,
      alertSentCount: 1,
      createdAt: new Date().toISOString(),
    },
    {
      id: 'ex_03',
      title: 'Atoms & Motion Revision Quiz',
      batchId: 'batch_9s',
      subject: 'Science',
      date: isoDateOffset(9),
      time: '3:30 PM – 4:30 PM',
      room: 'Hall B',
      syllabus: 'Ch 3 Atoms & Molecules, Ch 8 Motion',
      maxMarks: 25,
      alertSentCount: 0,
      createdAt: new Date().toISOString(),
    },
  ];

  return {
    institute: {
      name: 'BrightMinds Tuition Classes',
      teacherName: 'Prof. Tarun Sharma',
      phone: '+91 98200 11000',
      address: '2nd Floor, Saraswati Plaza, Main Road',
      upiId: 'brightminds@upi',
      receiptCounter: 1007,
      rollCounter: 107,
    },
    batches,
    students,
    receipts,
    exams,
  };
}

let tState = null;
let writeQueue = Promise.resolve();

async function persist() {
  await fs.mkdir(DATA_DIR, { recursive: true });
  const tmp = `${TUITION_PATH}.tmp`;
  const payload = JSON.stringify(tState, null, 2);
  writeQueue = writeQueue.then(async () => {
    await fs.writeFile(tmp, payload, 'utf8');
    await fs.rename(tmp, TUITION_PATH);
  });
  return writeQueue;
}

export async function initTuitionStore() {
  await fs.mkdir(DATA_DIR, { recursive: true });
  try {
    const raw = await fs.readFile(TUITION_PATH, 'utf8');
    tState = JSON.parse(raw);
    if (!tState.institute) tState.institute = createSeedData().institute;
    if (!Array.isArray(tState.batches)) tState.batches = createSeedData().batches;
    if (!Array.isArray(tState.students)) tState.students = createSeedData().students;
    if (!Array.isArray(tState.receipts)) tState.receipts = createSeedData().receipts;
    if (!Array.isArray(tState.exams)) tState.exams = createSeedData().exams;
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
    batchName: batchesById.get(s.batchId)?.name || 'Unassigned',
    groupLink: batchesById.get(s.batchId)?.groupLink || '',
  }));
  const totalDue = students.reduce((sum, s) => sum + Number(s.feesDue || 0), 0);
  const dueCount = students.filter((s) => Number(s.feesDue || 0) > 0).length;
  const paidCount = students.length - dueCount;
  const monthlyExpected = students.reduce((sum, s) => sum + Number(s.monthlyFee || 0), 0);

  return {
    institute: tState.institute,
    batches: tState.batches,
    students,
    receipts: [...tState.receipts].sort((a, b) => new Date(b.createdAt) - new Date(a.createdAt)),
    exams: [...tState.exams].sort((a, b) => String(a.date).localeCompare(String(b.date))),
    summary: {
      totalStudents: students.length,
      paidCount,
      dueCount,
      totalDue,
      monthlyExpected,
      totalExams: tState.exams.length,
      totalReceipts: tState.receipts.length,
    },
  };
}

export function getInstitute() {
  return tState.institute;
}

export async function updateInstitute(patch = {}) {
  const allowed = ['name', 'teacherName', 'phone', 'address', 'upiId'];
  for (const k of allowed) {
    if (patch[k] !== undefined) tState.institute[k] = String(patch[k]).trim();
  }
  await persist();
  return tState.institute;
}

export function findBatch(batchId) {
  return tState.batches.find((b) => b.id === batchId) || null;
}

export async function saveBatch(batch = {}) {
  if (batch.id) {
    const idx = tState.batches.findIndex((b) => b.id === batch.id);
    if (idx >= 0) {
      tState.batches[idx] = {
        ...tState.batches[idx],
        name: batch.name !== undefined ? String(batch.name).trim() : tState.batches[idx].name,
        subject: batch.subject !== undefined ? String(batch.subject).trim() : tState.batches[idx].subject,
        schedule: batch.schedule !== undefined ? String(batch.schedule).trim() : tState.batches[idx].schedule,
        monthlyFee: batch.monthlyFee !== undefined ? Number(batch.monthlyFee || 0) : tState.batches[idx].monthlyFee,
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
    monthlyFee: Number(batch.monthlyFee || 0),
    groupLink: String(batch.groupLink || '').trim(),
  };
  tState.batches.push(created);
  await persist();
  return created;
}

export async function deleteBatch(batchId) {
  tState.batches = tState.batches.filter((b) => b.id !== batchId);
  await persist();
  return true;
}

export function findStudent(studentId) {
  const s = tState.students.find((x) => x.id === studentId);
  if (!s) return null;
  const b = findBatch(s.batchId);
  return { ...s, batchName: b?.name || 'Unassigned', groupLink: b?.groupLink || '' };
}

export function findReceipt(receiptId) {
  return tState.receipts.find((r) => r.id === receiptId || r.receiptNo === receiptId) || null;
}

export function getStudentsForBatch(batchId) {
  const all = getTuitionSnapshot().students;
  if (!batchId || batchId === 'all') return all;
  return all.filter((s) => s.batchId === batchId);
}

export async function admitStudent(data = {}) {
  const studentName = String(data.studentName || '').trim();
  const parentPhone = String(data.parentPhone || '').trim();
  if (!studentName || !parentPhone) {
    throw new Error('Student name and parent WhatsApp phone are required.');
  }

  const batch = findBatch(data.batchId) || tState.batches[0];
  const admissionFee = Math.max(0, Number(data.admissionFee ?? 0));
  const monthlyFee = Math.max(0, Number(data.monthlyFee ?? batch?.monthlyFee ?? 0));
  const totalFee = admissionFee + monthlyFee;
  const amountPaid = Math.max(0, Number(data.amountPaid ?? 0));
  const balanceDue = Math.max(0, totalFee - amountPaid);

  const rollNo = `BM-${tState.institute.rollCounter++}`;
  const receiptNo = `RCP-${new Date().getFullYear()}-${tState.institute.receiptCounter++}`;
  const nowIso = new Date().toISOString();

  const student = {
    id: makeId('stu'),
    rollNo,
    studentName,
    parentName: String(data.parentName || '').trim(),
    parentPhone,
    studentPhone: String(data.studentPhone || '').trim(),
    batchId: batch?.id || '',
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
    batchName: batch?.name || 'General Batch',
    admissionFee,
    tuitionFee: monthlyFee,
    totalFee,
    amountPaid,
    balanceDue,
    paymentMode: student.lastPaymentMode,
    notes: student.notes || 'Admission registration & first month fee',
    createdAt: nowIso,
  };

  tState.students.unshift(student);
  tState.receipts.unshift(receipt);
  await persist();

  return {
    student: { ...student, batchName: batch?.name || 'General Batch', groupLink: batch?.groupLink || '' },
    receipt,
    batch,
  };
}

export async function recordFeePayment(studentId, { amountPaid, paymentMode = 'UPI', notes = '', addMonthlyCycle = false } = {}) {
  const s = tState.students.find((x) => x.id === studentId);
  if (!s) throw new Error('Student not found.');
  const batch = findBatch(s.batchId);

  const cycleFee = addMonthlyCycle ? Number(s.monthlyFee || 0) : 0;
  const previousDue = Number(s.feesDue || 0) + cycleFee;
  const paidNow = Math.max(0, Number(amountPaid ?? previousDue));
  if (paidNow <= 0) throw new Error('Enter a payment amount greater than 0.');

  const balanceDue = Math.max(0, previousDue - paidNow);
  const receiptNo = `RCP-${new Date().getFullYear()}-${tState.institute.receiptCounter++}`;

  s.totalPaid = Number(s.totalPaid || 0) + paidNow;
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
    batchName: batch?.name || 'General Batch',
    admissionFee: 0,
    tuitionFee: previousDue,
    totalFee: previousDue,
    amountPaid: paidNow,
    balanceDue,
    paymentMode: s.lastPaymentMode,
    notes: String(notes || 'Tuition fee payment received').trim(),
    createdAt: new Date().toISOString(),
  };

  tState.receipts.unshift(receipt);
  await persist();
  return { student: { ...s, batchName: batch?.name || 'General Batch', groupLink: batch?.groupLink || '' }, receipt };
}

export async function addMonthlyFeeDue(batchId = 'all') {
  let count = 0;
  for (const s of tState.students) {
    if (batchId !== 'all' && s.batchId !== batchId) continue;
    s.feesDue = Number(s.feesDue || 0) + Number(s.monthlyFee || 0);
    s.status = s.feesDue > 0 ? (s.totalPaid > 0 && s.feesDue < s.monthlyFee ? 'partial' : 'due') : 'paid';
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
    maxMarks: Number(data.maxMarks || 50),
    alertSentCount: 0,
    createdAt: new Date().toISOString(),
  };
  tState.exams.unshift(exam);
  await persist();
  return exam;
}

export async function recordExamAlertSent(examId, count = 1) {
  const ex = tState.exams.find((e) => e.id === examId);
  if (!ex) return null;
  ex.alertSentCount = Number(ex.alertSentCount || 0) + Number(count || 1);
  await persist();
  return ex;
}

export async function deleteExam(examId) {
  tState.exams = tState.exams.filter((e) => e.id !== examId);
  await persist();
  return true;
}
