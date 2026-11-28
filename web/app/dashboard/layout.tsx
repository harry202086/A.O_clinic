'use client';

import { useEffect, useState } from 'react';
import { useRouter } from 'next/navigation';
import { onAuthStateChanged, User } from 'firebase/auth';
import { auth } from '@/lib/firebase';
import Link from 'next/link';

export default function DashboardLayout({
  children,
}: {
  children: React.ReactNode;
}) {
  const [user, setUser] = useState<User | null>(null);
  const [loading, setLoading] = useState(true);
  const router = useRouter();

  useEffect(() => {
    const unsubscribe = onAuthStateChanged(auth, (user) => {
      if (user) {
        setUser(user);
      } else {
        router.push('/login');
      }
      setLoading(false);
    });

    return () => unsubscribe();
  }, [router]);

  if (loading) {
    return (
      <div className="min-h-screen flex items-center justify-center bg-gray-100">
        <div className="text-xl">Loading...</div>
      </div>
    );
  }

  return (
    <div className="flex min-h-screen">
      <div className="w-64 bg-blue-800 text-white p-6">
        <h2 className="text-xl font-bold mb-8">AO Clinic</h2>
        <nav className="space-y-2">
          <Link href="/dashboard" className="block p-3 rounded hover:bg-blue-700">Dashboard</Link>
          <Link href="/dashboard/patients" className="block p-3 rounded hover:bg-blue-700">Patients</Link>
          <Link href="/dashboard/appointments" className="block p-3 rounded hover:bg-blue-700">Appointments</Link>
          <Link href="/dashboard/financial" className="block p-3 rounded hover:bg-blue-700">Financial</Link>
        </nav>
      </div>
      <div className="flex-1 bg-gray-50 p-8">
        {children}
      </div>
    </div>
  );
}
