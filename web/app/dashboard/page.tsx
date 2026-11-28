'use client';

import { useState, useEffect } from 'react';
import { collection, getDocs } from 'firebase/firestore';
import { db, auth } from '@/lib/firebase';

export default function DashboardPage() {
  const [stats, setStats] = useState({
    patients: 0,
    appointments: 0,
    todayRevenue: 0,
  });
  const [clinicId, setClinicId] = useState<string | null>(null);

  // For now, we'll use a placeholder clinic ID. You'll need to set up user profiles in Firestore
  // to get the actual clinicId for the logged-in user.

  useEffect(() => {
    // Placeholder: In real app, you'd get the clinicId from the user's profile
    setClinicId('demo_clinic');
  }, []);

  useEffect(() => {
    const fetchStats = async () => {
      if (!clinicId) return;

      try {
        const patientsSnapshot = await getDocs(collection(db, `clinics/${clinicId}/patients`));
        const appointmentsSnapshot = await getDocs(collection(db, `clinics/${clinicId}/appointments`));

        setStats({
          patients: patientsSnapshot.size,
          appointments: appointmentsSnapshot.size,
          todayRevenue: 0,
        });
      } catch (error) {
        console.error('Error fetching stats:', error);
      }
    };

    fetchStats();
  }, [clinicId]);

  return (
    <div>
      <h1 className="text-3xl font-bold mb-8 text-gray-800">Dashboard</h1>
      
      <div className="grid grid-cols-1 md:grid-cols-3 gap-6 mb-8">
        <div className="bg-white p-6 rounded-lg shadow-md">
          <h3 className="text-lg font-semibold text-gray-700 mb-2">Total Patients</h3>
          <p className="text-3xl font-bold text-blue-600">{stats.patients}</p>
        </div>
        
        <div className="bg-white p-6 rounded-lg shadow-md">
          <h3 className="text-lg font-semibold text-gray-700 mb-2">Appointments</h3>
          <p className="text-3xl font-bold text-green-600">{stats.appointments}</p>
        </div>
        
        <div className="bg-white p-6 rounded-lg shadow-md">
          <h3 className="text-lg font-semibold text-gray-700 mb-2">Today's Revenue</h3>
          <p className="text-3xl font-bold text-orange-600">{stats.todayRevenue} EGP</p>
        </div>
      </div>

      <div className="bg-white p-6 rounded-lg shadow-md">
        <h2 className="text-xl font-bold mb-4 text-gray-800">Welcome to AO Clinic Web Portal!</h2>
        <p className="text-gray-600">
          This is the starting point for managing your clinic from your PC.
        </p>
      </div>
    </div>
  );
}
