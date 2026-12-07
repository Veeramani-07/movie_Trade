import React from 'react';

const LoadingSpinner = ({ message = 'Loading...' }) => (
  <div className="flex flex-col items-center justify-center py-16 gap-4">
    <div className="w-12 h-12 border-4 border-gray-700 border-t-red-600 rounded-full animate-spin" />
    <p className="text-gray-400 text-sm">{message}</p>
  </div>
);

export default LoadingSpinner;
